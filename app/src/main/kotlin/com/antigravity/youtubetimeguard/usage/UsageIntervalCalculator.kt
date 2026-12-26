package com.antigravity.youtubetimeguard.usage

enum class RawEventType {
  RESUMED,
  PAUSED,
  SCREEN_OFF,
}

data class RawUsageEvent(
  val packageName: String,
  val timestampMs: Long,
  val type: RawEventType,
  val className: String = "",
)

/**
 * Pure, deterministic calculator that reconstructs exact per-package foreground durations
 * within a [windowStartMs, windowEndMs] window from Android UsageEvents.
 *
 * Properly handles intra-app Activity transitions where Activity B resumes before Activity A
 * emits its delayed PAUSED event.
 */
object UsageIntervalCalculator {
  private const val MAX_ORPHAN_SESSION_MS = 3 * 60 * 60 * 1000L // 3h safety cap for unclosed sessions

  fun calculateDurationsByPackage(
    events: List<RawUsageEvent>,
    targetPackages: Set<String>,
    windowStartMs: Long,
    windowEndMs: Long,
  ): Map<String, Long> {
    if (windowEndMs <= windowStartMs || targetPackages.isEmpty()) {
      return targetPackages.associateWith { 0L }
    }

    val totals = targetPackages.associateWith { 0L }.toMutableMap()
    var activePackage: String? = null
    var activeClassName: String = ""
    var activeStartMs: Long = windowStartMs

    val sorted = events.sortedBy { it.timestampMs }

    fun closeActiveSession(closeAtMs: Long) {
      val pkg = activePackage ?: return
      if (pkg in targetPackages) {
        val clampedStart = activeStartMs.coerceIn(windowStartMs, windowEndMs)
        val clampedEnd = closeAtMs.coerceIn(windowStartMs, windowEndMs)
        if (clampedEnd > clampedStart) {
          val duration = (clampedEnd - clampedStart).coerceAtMost(MAX_ORPHAN_SESSION_MS)
          totals[pkg] = (totals[pkg] ?: 0L) + duration
        }
      }
      activePackage = null
      activeClassName = ""
    }

    for (event in sorted) {
      if (event.timestampMs > windowEndMs) break
      when (event.type) {
        RawEventType.SCREEN_OFF -> {
          closeActiveSession(event.timestampMs)
        }
        RawEventType.RESUMED -> {
          if (activePackage != null && activePackage != event.packageName) {
            closeActiveSession(event.timestampMs)
          }
          if (activePackage != event.packageName) {
            activePackage = event.packageName
            activeStartMs = maxOf(event.timestampMs, windowStartMs)
          }
          activeClassName = event.className
        }
        RawEventType.PAUSED -> {
          if (activePackage == event.packageName) {
            // Ignore delayed PAUSED from a previous Activity inside the same package
            val sameActivityOrUnknown =
              event.className.isEmpty() ||
                activeClassName.isEmpty() ||
                event.className == activeClassName
            if (sameActivityOrUnknown) {
              closeActiveSession(event.timestampMs)
            }
          }
        }
      }
    }

    if (activePackage != null) {
      closeActiveSession(windowEndMs)
    }

    return totals
  }
}
