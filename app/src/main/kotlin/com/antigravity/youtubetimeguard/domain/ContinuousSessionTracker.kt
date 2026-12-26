package com.antigravity.youtubetimeguard.domain

data class EyeBreakSessionState(
  val continuousWatchedMs: Long = 0L,
  val isEyeBreakActive: Boolean = false,
  val breakRemainingSeconds: Int = 0,
)

/**
 * Tracks uninterrupted viewing sessions across YouTube & YouTube Kids to trigger
 * periodic 20-20-20 eye-rest breaks (e.g. every 30 minutes of continuous viewing).
 */
class ContinuousSessionTracker {
  private var lastTickEpochMs: Long = 0L
  private var accumulatedWatchingMs: Long = 0L
  private var awayAccumulatedMs: Long = 0L
  private var activeBreakEndEpochMs: Long = 0L

  @Synchronized
  fun onTick(
    nowEpochMs: Long,
    isWatchingMonitoredApp: Boolean,
    eyeBreakEnabled: Boolean,
    intervalMinutes: Int,
    breakDurationSeconds: Int,
  ): EyeBreakSessionState {
    if (!eyeBreakEnabled) {
      reset()
      return EyeBreakSessionState()
    }

    val deltaMs =
      if (lastTickEpochMs == 0L) 0L else (nowEpochMs - lastTickEpochMs).coerceIn(0L, MAX_TICK_GAP_MS)
    lastTickEpochMs = nowEpochMs

    // If an eye break is currently counting down
    if (activeBreakEndEpochMs > 0L) {
      val remainingMs = activeBreakEndEpochMs - nowEpochMs
      if (remainingMs <= 0L) {
        // Eye break finished! Reset continuous timer for a fresh session
        activeBreakEndEpochMs = 0L
        accumulatedWatchingMs = 0L
        awayAccumulatedMs = 0L
        return EyeBreakSessionState(
          continuousWatchedMs = 0L,
          isEyeBreakActive = false,
          breakRemainingSeconds = 0,
        )
      }
      return EyeBreakSessionState(
        continuousWatchedMs = intervalMinutes * 60_000L,
        isEyeBreakActive = true,
        breakRemainingSeconds = ((remainingMs + 999L) / 1000L).toInt(),
      )
    }

    val thresholdMs = intervalMinutes.coerceAtLeast(1) * 60_000L
    val requiredRestResetMs = (breakDurationSeconds.coerceAtLeast(30) * 1000L)

    if (isWatchingMonitoredApp) {
      awayAccumulatedMs = 0L
      accumulatedWatchingMs += deltaMs
      if (accumulatedWatchingMs >= thresholdMs) {
        activeBreakEndEpochMs = nowEpochMs + (breakDurationSeconds * 1000L)
        return EyeBreakSessionState(
          continuousWatchedMs = thresholdMs,
          isEyeBreakActive = true,
          breakRemainingSeconds = breakDurationSeconds,
        )
      }
    } else {
      awayAccumulatedMs += deltaMs
      // Only reset continuous watching counter if child actually rested away from YouTube
      // for at least the configured break duration (ignoring brief 5-15s home/notification switches)
      if (awayAccumulatedMs >= requiredRestResetMs) {
        accumulatedWatchingMs = 0L
      }
    }

    return EyeBreakSessionState(
      continuousWatchedMs = accumulatedWatchingMs,
      isEyeBreakActive = false,
      breakRemainingSeconds = 0,
    )
  }

  @Synchronized
  fun skipActiveBreakByParent() {
    activeBreakEndEpochMs = 0L
    accumulatedWatchingMs = 0L
    awayAccumulatedMs = 0L
  }

  @Synchronized
  fun reset() {
    lastTickEpochMs = 0L
    accumulatedWatchingMs = 0L
    awayAccumulatedMs = 0L
    activeBreakEndEpochMs = 0L
  }

  @Synchronized
  fun snapshot(nowEpochMs: Long = System.currentTimeMillis()): EyeBreakSessionState {
    if (activeBreakEndEpochMs > nowEpochMs) {
      val rem = ((activeBreakEndEpochMs - nowEpochMs + 999L) / 1000L).toInt()
      return EyeBreakSessionState(
        continuousWatchedMs = accumulatedWatchingMs,
        isEyeBreakActive = true,
        breakRemainingSeconds = rem,
      )
    }
    return EyeBreakSessionState(
      continuousWatchedMs = accumulatedWatchingMs,
      isEyeBreakActive = false,
      breakRemainingSeconds = 0,
    )
  }

  companion object {
    private const val MAX_TICK_GAP_MS = 15_000L
  }
}
