package com.antigravity.youtubetimeguard.data

import com.antigravity.youtubetimeguard.domain.MathDifficulty
import com.antigravity.youtubetimeguard.domain.MonitoredApp
import com.antigravity.youtubetimeguard.remote.DeviceRole

data class GuardConfig(
  val deviceRole: DeviceRole = DeviceRole.UNSET,
  val isPinSet: Boolean = false,
  val pinSalt: String = "",
  val pinHash: String = "",
  val failedPinAttempts: Int = 0,
  val pinLockoutUntilMs: Long = 0L,
  val isMonitoringEnabled: Boolean = true,
  val dailyLimitMinutes: Int = 60,
  val earlyWarningMinutes: Int = 5,
  val monitorYouTube: Boolean = true,
  val monitorYouTubeKids: Boolean = true,
  val eyeBreakEnabled: Boolean = true,
  val eyeBreakIntervalMinutes: Int = 30,
  val eyeBreakDurationSeconds: Int = 120,
  val allowMathBonus: Boolean = true,
  val mathBonusMinutes: Int = 15,
  val maxMathBonusPerDay: Int = 1,
  val mathDifficulty: MathDifficulty = MathDifficulty.MEDIUM,
  val activeDateKey: String = "",
  val bonusMinutesToday: Int = 0,
  val mathBonusUsedToday: Int = 0,
  val warningSentThresholdMinutes: Int = -1,
  // Child remote-sync state
  val pairCode: String = "",
  val childDeviceToken: String = "",
  val childDisplayName: String = "Máy của bé",
  val isRemoteLocked: Boolean = false,
  val remoteLockMessage: String = "",
  val remoteLockedAtMs: Long = 0L,
  val remoteCommandVersion: Long = 0L,
  val localClearedCommandVersion: Long = -1L,
  val lastRemoteSyncMs: Long = 0L,
  // Parent remote-controller linked credentials
  val parentLinkedPairCode: String = "",
  val parentLinkedPin: String = "",
) {
  val effectiveDailyLimitMinutes: Int
    get() = (dailyLimitMinutes + bonusMinutesToday).coerceAtLeast(1)

  val effectiveDailyLimitMs: Long
    get() = effectiveDailyLimitMinutes * 60_000L

  val canUseMathBonusToday: Boolean
    get() = allowMathBonus && mathBonusUsedToday < maxMathBonusPerDay

  val hasLinkedChildInParentMode: Boolean
    get() = parentLinkedPairCode.length == 6 && parentLinkedPin.length == 4

  fun activeMonitoredPackages(): Set<String> {
    val result = mutableSetOf<String>()
    if (monitorYouTube) result.add(MonitoredApp.YOUTUBE.packageName)
    if (monitorYouTubeKids) result.add(MonitoredApp.YOUTUBE_KIDS.packageName)
    return result
  }

  fun isPinLockedOut(nowMs: Long): Boolean = pinLockoutUntilMs > nowMs

  fun remainingLockoutSeconds(nowMs: Long): Int {
    if (pinLockoutUntilMs <= nowMs) return 0
    return ((pinLockoutUntilMs - nowMs + 999L) / 1000L).toInt()
  }
}
