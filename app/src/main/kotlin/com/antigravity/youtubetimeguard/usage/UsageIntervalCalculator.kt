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
)

/**
 * Pure, deterministic calculator that reconstructs exact per-package foreground durations
 * within a [windowStartMs, windowEndMs] window from Android UsageEvents.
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
        }
        RawEventType.PAUSED -> {
          if (activePackage == event.packageName) {
            closeActiveSession(event.timestampMs)
          }
        }
      }
    }

    // If a target app is still active at windowEndMs (e.g. currently watching right now)
    if (activePackage != null) {
      closeActiveSession(windowEndMs)
    }

    return totals
  }
}
