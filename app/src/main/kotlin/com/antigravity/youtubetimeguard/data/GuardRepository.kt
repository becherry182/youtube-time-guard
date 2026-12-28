package com.antigravity.youtubetimeguard.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.antigravity.youtubetimeguard.domain.MathDifficulty
import com.antigravity.youtubetimeguard.domain.PinSecurityManager
import com.antigravity.youtubetimeguard.remote.DeviceRole
import com.antigravity.youtubetimeguard.remote.PairingCodeGenerator
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PinVerifyResult {
  data object Success : PinVerifyResult
  data class InvalidPin(val remainingAttempts: Int) : PinVerifyResult
  data class LockedOut(val remainingSeconds: Int) : PinVerifyResult
}

class GuardRepository private constructor(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _configFlow = MutableStateFlow(loadNormalizedConfig())
  val configFlow: StateFlow<GuardConfig> = _configFlow.asStateFlow()

  val currentConfig: GuardConfig
    get() {
      ensureTodayNormalized()
      return _configFlow.value
    }

  @Synchronized
  fun ensureTodayNormalized(todayKey: String = todayDateKey()) {
    val current = _configFlow.value
    if (current.activeDateKey != todayKey) {
      prefs.edit()
        .putString(KEY_ACTIVE_DATE, todayKey)
        .putInt(KEY_BONUS_MINUTES_TODAY, 0)
        .putInt(KEY_MATH_BONUS_USED_TODAY, 0)
        .putInt(KEY_WARNING_SENT_THRESHOLD, -1)
        .apply()
      _configFlow.value = loadFromPrefs(todayKey)
    }
  }

  @Synchronized
  fun setDeviceRole(role: DeviceRole) {
    prefs.edit().putString(KEY_DEVICE_ROLE, role.name).apply()
    if (role == DeviceRole.CHILD) {
      ensureChildPairingIdentity()
    }
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun ensureChildPairingIdentity(): Pair<String, String> {
    var code = prefs.getString(KEY_PAIR_CODE, "") ?: ""
    var token = prefs.getString(KEY_CHILD_DEVICE_TOKEN, "") ?: ""
    var changed = false
    if (!PairingCodeGenerator.isValidCode(code)) {
      code = PairingCodeGenerator.generateCode()
      changed = true
    }
    if (token.length < 16) {
      token = PairingCodeGenerator.generateDeviceToken()
      changed = true
    }
    if (changed) {
      prefs.edit()
        .putString(KEY_PAIR_CODE, code)
        .putString(KEY_CHILD_DEVICE_TOKEN, token)
        .apply()
    }
    return code to token
  }

  @Synchronized
  fun updateChildDisplayName(name: String) {
    val cleaned = name.trim().take(40).ifBlank { defaultDeviceDisplayName() }
    prefs.edit().putString(KEY_CHILD_DISPLAY_NAME, cleaned).apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun applyRemoteLockStateFromServer(
    remoteLocked: Boolean,
    message: String,
    lockedAtMs: Long,
    commandVersion: Long,
    syncedAtMs: Long = System.currentTimeMillis(),
  ): Boolean {
    val current = _configFlow.value
    // If parent unlocked locally via PIN while offline, ignore stale remoteLocked until server catches up
    val effectivelyLocked =
      if (remoteLocked && commandVersion <= current.localClearedCommandVersion) {
        false
      } else {
        remoteLocked
      }

    val newlyLocked = effectivelyLocked && !current.isRemoteLocked
    prefs.edit()
      .putBoolean(KEY_IS_REMOTE_LOCKED, effectivelyLocked)
      .putString(KEY_REMOTE_LOCK_MESSAGE, if (effectivelyLocked) message else "")
      .putLong(KEY_REMOTE_LOCKED_AT_MS, if (effectivelyLocked) lockedAtMs else 0L)
      .putLong(KEY_REMOTE_COMMAND_VERSION, commandVersion)
      .putLong(KEY_LAST_REMOTE_SYNC_MS, syncedAtMs)
      .apply()
    _configFlow.value = loadNormalizedConfig()
    return newlyLocked
  }

  @Synchronized
  fun clearRemoteLockLocallyByParentPin() {
    val current = _configFlow.value
    prefs.edit()
      .putBoolean(KEY_IS_REMOTE_LOCKED, false)
      .putString(KEY_REMOTE_LOCK_MESSAGE, "")
      .putLong(KEY_REMOTE_LOCKED_AT_MS, 0L)
      .putLong(KEY_LOCAL_CLEARED_CMD_VERSION, current.remoteCommandVersion)
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun saveParentLinkedChild(pairCode: String, pin: String) {
    val norm = PairingCodeGenerator.normalize(pairCode)
    prefs.edit()
      .putString(KEY_DEVICE_ROLE, DeviceRole.PARENT.name)
      .putString(KEY_PARENT_LINKED_PAIR_CODE, norm)
      .putString(KEY_PARENT_LINKED_PIN, pin)
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun clearParentLinkedChild() {
    prefs.edit()
      .putString(KEY_PARENT_LINKED_PAIR_CODE, "")
      .putString(KEY_PARENT_LINKED_PIN, "")
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun setupOrUpdatePin(newPin: String): Boolean {
    if (!PinSecurityManager.isValidPinFormat(newPin)) return false
    val salt = PinSecurityManager.generateSalt()
    val hash = PinSecurityManager.hashPin(newPin, salt)
    val today = todayDateKey()
    ensureChildPairingIdentity()
    prefs.edit()
      .putString(KEY_DEVICE_ROLE, DeviceRole.CHILD.name)
      .putBoolean(KEY_IS_PIN_SET, true)
      .putString(KEY_PIN_SALT, salt)
      .putString(KEY_PIN_HASH, hash)
      .putInt(KEY_FAILED_PIN_ATTEMPTS, 0)
      .putLong(KEY_PIN_LOCKOUT_UNTIL, 0L)
      .putString(KEY_ACTIVE_DATE, today)
      .apply()
    _configFlow.value = loadFromPrefs(today)
    return true
  }

  @Synchronized
  fun verifyPin(inputPin: String, nowMs: Long = System.currentTimeMillis()): PinVerifyResult {
    ensureTodayNormalized()
    val current = _configFlow.value
    if (current.isPinLockedOut(nowMs)) {
      return PinVerifyResult.LockedOut(current.remainingLockoutSeconds(nowMs))
    }
    val valid = PinSecurityManager.verifyPin(inputPin, current.pinSalt, current.pinHash)
    if (valid) {
      if (current.failedPinAttempts > 0 || current.pinLockoutUntilMs > 0L) {
        prefs.edit()
          .putInt(KEY_FAILED_PIN_ATTEMPTS, 0)
          .putLong(KEY_PIN_LOCKOUT_UNTIL, 0L)
          .apply()
        _configFlow.value = loadNormalizedConfig()
      }
      return PinVerifyResult.Success
    }

    val nextAttempts = current.failedPinAttempts + 1
    return if (nextAttempts >= PinSecurityManager.MAX_FAILED_ATTEMPTS) {
      val lockoutUntil = nowMs + PinSecurityManager.LOCKOUT_DURATION_MS
      prefs.edit()
        .putInt(KEY_FAILED_PIN_ATTEMPTS, 0)
        .putLong(KEY_PIN_LOCKOUT_UNTIL, lockoutUntil)
        .apply()
      val updated = loadNormalizedConfig()
      _configFlow.value = updated
      PinVerifyResult.LockedOut(updated.remainingLockoutSeconds(nowMs))
    } else {
      prefs.edit().putInt(KEY_FAILED_PIN_ATTEMPTS, nextAttempts).apply()
      _configFlow.value = loadNormalizedConfig()
      PinVerifyResult.InvalidPin(PinSecurityManager.MAX_FAILED_ATTEMPTS - nextAttempts)
    }
  }

  @Synchronized
  fun setMonitoringEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_MONITORING_ENABLED, enabled).apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun updateDailyLimit(minutes: Int) {
    val clamped = minutes.coerceIn(15, 360)
    prefs.edit()
      .putInt(KEY_DAILY_LIMIT_MINUTES, clamped)
      .putInt(KEY_WARNING_SENT_THRESHOLD, -1)
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun updateEarlyWarningMinutes(minutes: Int) {
    val clamped = minutes.coerceIn(1, 30)
    prefs.edit()
      .putInt(KEY_EARLY_WARNING_MINUTES, clamped)
      .putInt(KEY_WARNING_SENT_THRESHOLD, -1)
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun updateMonitoredApps(youtube: Boolean, youtubeKids: Boolean) {
    val finalYouTube = if (!youtube && !youtubeKids) true else youtube
    prefs.edit()
      .putBoolean(KEY_MONITOR_YOUTUBE, finalYouTube)
      .putBoolean(KEY_MONITOR_YOUTUBE_KIDS, youtubeKids)
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun updateEyeBreakConfig(
    enabled: Boolean,
    intervalMinutes: Int,
    durationSeconds: Int,
  ) {
    prefs.edit()
      .putBoolean(KEY_EYE_BREAK_ENABLED, enabled)
      .putInt(KEY_EYE_BREAK_INTERVAL_MIN, intervalMinutes.coerceIn(10, 90))
      .putInt(KEY_EYE_BREAK_DURATION_SEC, durationSeconds.coerceIn(30, 600))
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun updateMathBonusConfig(
    allowMathBonus: Boolean,
    bonusMinutes: Int,
    maxPerDay: Int,
    difficulty: MathDifficulty,
  ) {
    prefs.edit()
      .putBoolean(KEY_ALLOW_MATH_BONUS, allowMathBonus)
      .putInt(KEY_MATH_BONUS_MINUTES, bonusMinutes.coerceIn(5, 60))
      .putInt(KEY_MAX_MATH_BONUS_PER_DAY, maxPerDay.coerceIn(1, 5))
      .putString(KEY_MATH_DIFFICULTY, difficulty.name)
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun grantParentBonusMinutes(extraMinutes: Int) {
    ensureTodayNormalized()
    val current = _configFlow.value
    val updatedBonus = (current.bonusMinutesToday + extraMinutes).coerceIn(0, 360)
    prefs.edit()
      .putInt(KEY_BONUS_MINUTES_TODAY, updatedBonus)
      .putInt(KEY_WARNING_SENT_THRESHOLD, -1)
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun resetBonusMinutesToday() {
    ensureTodayNormalized()
    prefs.edit()
      .putInt(KEY_BONUS_MINUTES_TODAY, 0)
      .putInt(KEY_MATH_BONUS_USED_TODAY, 0)
      .putInt(KEY_WARNING_SENT_THRESHOLD, -1)
      .apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun claimMathBonusToday(): Boolean {
    ensureTodayNormalized()
    val current = _configFlow.value
    if (!current.canUseMathBonusToday) return false
    prefs.edit()
      .putInt(KEY_BONUS_MINUTES_TODAY, current.bonusMinutesToday + current.mathBonusMinutes)
      .putInt(KEY_MATH_BONUS_USED_TODAY, current.mathBonusUsedToday + 1)
      .putInt(KEY_WARNING_SENT_THRESHOLD, -1)
      .apply()
    _configFlow.value = loadNormalizedConfig()
    return true
  }

  @Synchronized
  fun markEarlyWarningSent(effectiveLimitMinutes: Int) {
    ensureTodayNormalized()
    prefs.edit().putInt(KEY_WARNING_SENT_THRESHOLD, effectiveLimitMinutes).apply()
    _configFlow.value = loadNormalizedConfig()
  }

  @Synchronized
  fun saveDailyWatchedSnapshot(dateKey: String, youtubeMs: Long, youtubeKidsMs: Long) {
    val prevYt = prefs.getLong("hist_yt_$dateKey", 0L)
    val prevKids = prefs.getLong("hist_kids_$dateKey", 0L)
    if (youtubeMs > prevYt || youtubeKidsMs > prevKids) {
      prefs.edit()
        .putLong("hist_yt_$dateKey", maxOf(youtubeMs, prevYt))
        .putLong("hist_kids_$dateKey", maxOf(youtubeKidsMs, prevKids))
        .apply()
    }
  }

  fun getSavedDailySnapshot(dateKey: String): Pair<Long, Long> {
    val yt = prefs.getLong("hist_yt_$dateKey", 0L)
    val kids = prefs.getLong("hist_kids_$dateKey", 0L)
    return yt to kids
  }

  private fun loadNormalizedConfig(): GuardConfig {
    val today = todayDateKey()
    val storedDate = prefs.getString(KEY_ACTIVE_DATE, "") ?: ""
    if (storedDate != today) {
      prefs.edit()
        .putString(KEY_ACTIVE_DATE, today)
        .putInt(KEY_BONUS_MINUTES_TODAY, 0)
        .putInt(KEY_MATH_BONUS_USED_TODAY, 0)
        .putInt(KEY_WARNING_SENT_THRESHOLD, -1)
        .apply()
    }
    return loadFromPrefs(today)
  }

  private fun loadFromPrefs(today: String): GuardConfig {
    val diffName = prefs.getString(KEY_MATH_DIFFICULTY, MathDifficulty.MEDIUM.name)
    val difficulty =
      MathDifficulty.entries.firstOrNull { it.name == diffName } ?: MathDifficulty.MEDIUM

    val isPinSet = prefs.getBoolean(KEY_IS_PIN_SET, false)
    val storedRoleName = prefs.getString(KEY_DEVICE_ROLE, null)
    val role =
      if (storedRoleName != null) {
        DeviceRole.entries.firstOrNull { it.name == storedRoleName } ?: DeviceRole.UNSET
      } else if (isPinSet) {
        // Backward compatibility for users upgrading from v1.0.x
        DeviceRole.CHILD
      } else {
        DeviceRole.UNSET
      }

    var pairCode = prefs.getString(KEY_PAIR_CODE, "") ?: ""
    var childToken = prefs.getString(KEY_CHILD_DEVICE_TOKEN, "") ?: ""
    if (role == DeviceRole.CHILD && (!PairingCodeGenerator.isValidCode(pairCode) || childToken.length < 16)) {
      val (genCode, genToken) = ensureChildPairingIdentity()
      pairCode = genCode
      childToken = genToken
    }

    return GuardConfig(
      deviceRole = role,
      isPinSet = isPinSet,
      pinSalt = prefs.getString(KEY_PIN_SALT, "") ?: "",
      pinHash = prefs.getString(KEY_PIN_HASH, "") ?: "",
      failedPinAttempts = prefs.getInt(KEY_FAILED_PIN_ATTEMPTS, 0),
      pinLockoutUntilMs = prefs.getLong(KEY_PIN_LOCKOUT_UNTIL, 0L),
      isMonitoringEnabled = prefs.getBoolean(KEY_MONITORING_ENABLED, true),
      dailyLimitMinutes = prefs.getInt(KEY_DAILY_LIMIT_MINUTES, 60),
      earlyWarningMinutes = prefs.getInt(KEY_EARLY_WARNING_MINUTES, 5),
      monitorYouTube = prefs.getBoolean(KEY_MONITOR_YOUTUBE, true),
      monitorYouTubeKids = prefs.getBoolean(KEY_MONITOR_YOUTUBE_KIDS, true),
      eyeBreakEnabled = prefs.getBoolean(KEY_EYE_BREAK_ENABLED, true),
      eyeBreakIntervalMinutes = prefs.getInt(KEY_EYE_BREAK_INTERVAL_MIN, 30),
      eyeBreakDurationSeconds = prefs.getInt(KEY_EYE_BREAK_DURATION_SEC, 120),
      allowMathBonus = prefs.getBoolean(KEY_ALLOW_MATH_BONUS, true),
      mathBonusMinutes = prefs.getInt(KEY_MATH_BONUS_MINUTES, 15),
      maxMathBonusPerDay = prefs.getInt(KEY_MAX_MATH_BONUS_PER_DAY, 1),
      mathDifficulty = difficulty,
      activeDateKey = today,
      bonusMinutesToday = prefs.getInt(KEY_BONUS_MINUTES_TODAY, 0),
      mathBonusUsedToday = prefs.getInt(KEY_MATH_BONUS_USED_TODAY, 0),
      warningSentThresholdMinutes = prefs.getInt(KEY_WARNING_SENT_THRESHOLD, -1),
      pairCode = pairCode,
      childDeviceToken = childToken,
      childDisplayName =
        prefs.getString(KEY_CHILD_DISPLAY_NAME, defaultDeviceDisplayName())
          ?: defaultDeviceDisplayName(),
      isRemoteLocked = prefs.getBoolean(KEY_IS_REMOTE_LOCKED, false),
      remoteLockMessage = prefs.getString(KEY_REMOTE_LOCK_MESSAGE, "") ?: "",
      remoteLockedAtMs = prefs.getLong(KEY_REMOTE_LOCKED_AT_MS, 0L),
      remoteCommandVersion = prefs.getLong(KEY_REMOTE_COMMAND_VERSION, 0L),
      localClearedCommandVersion = prefs.getLong(KEY_LOCAL_CLEARED_CMD_VERSION, -1L),
      lastRemoteSyncMs = prefs.getLong(KEY_LAST_REMOTE_SYNC_MS, 0L),
      parentLinkedPairCode = prefs.getString(KEY_PARENT_LINKED_PAIR_CODE, "") ?: "",
      parentLinkedPin = prefs.getString(KEY_PARENT_LINKED_PIN, "") ?: "",
    )
  }

  private fun defaultDeviceDisplayName(): String {
    val model = Build.MODEL?.trim().orEmpty()
    return if (model.isNotBlank()) "Máy của bé ($model)".take(40) else "Máy của bé"
  }

  companion object {
    private const val PREFS_NAME = "youtube_time_guard_prefs"

    private const val KEY_DEVICE_ROLE = "device_role"
    private const val KEY_IS_PIN_SET = "is_pin_set"
    private const val KEY_PIN_SALT = "pin_salt"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_FAILED_PIN_ATTEMPTS = "failed_pin_attempts"
    private const val KEY_PIN_LOCKOUT_UNTIL = "pin_lockout_until"
    private const val KEY_MONITORING_ENABLED = "monitoring_enabled"
    private const val KEY_DAILY_LIMIT_MINUTES = "daily_limit_minutes"
    private const val KEY_EARLY_WARNING_MINUTES = "early_warning_minutes"
    private const val KEY_MONITOR_YOUTUBE = "monitor_youtube"
    private const val KEY_MONITOR_YOUTUBE_KIDS = "monitor_youtube_kids"
    private const val KEY_EYE_BREAK_ENABLED = "eye_break_enabled"
    private const val KEY_EYE_BREAK_INTERVAL_MIN = "eye_break_interval_min"
    private const val KEY_EYE_BREAK_DURATION_SEC = "eye_break_duration_sec"
    private const val KEY_ALLOW_MATH_BONUS = "allow_math_bonus"
    private const val KEY_MATH_BONUS_MINUTES = "math_bonus_minutes"
    private const val KEY_MAX_MATH_BONUS_PER_DAY = "max_math_bonus_per_day"
    private const val KEY_MATH_DIFFICULTY = "math_difficulty"
    private const val KEY_ACTIVE_DATE = "active_date"
    private const val KEY_BONUS_MINUTES_TODAY = "bonus_minutes_today"
    private const val KEY_MATH_BONUS_USED_TODAY = "math_bonus_used_today"
    private const val KEY_WARNING_SENT_THRESHOLD = "warning_sent_threshold"
    private const val KEY_PAIR_CODE = "pair_code"
    private const val KEY_CHILD_DEVICE_TOKEN = "child_device_token"
    private const val KEY_CHILD_DISPLAY_NAME = "child_display_name"
    private const val KEY_IS_REMOTE_LOCKED = "is_remote_locked"
    private const val KEY_REMOTE_LOCK_MESSAGE = "remote_lock_message"
    private const val KEY_REMOTE_LOCKED_AT_MS = "remote_locked_at_ms"
    private const val KEY_REMOTE_COMMAND_VERSION = "remote_command_version"
    private const val KEY_LOCAL_CLEARED_CMD_VERSION = "local_cleared_cmd_version"
    private const val KEY_LAST_REMOTE_SYNC_MS = "last_remote_sync_ms"
    private const val KEY_PARENT_LINKED_PAIR_CODE = "parent_linked_pair_code"
    private const val KEY_PARENT_LINKED_PIN = "parent_linked_pin"

    @Volatile private var INSTANCE: GuardRepository? = null

    fun getInstance(context: Context): GuardRepository {
      return INSTANCE
        ?: synchronized(this) {
          INSTANCE ?: GuardRepository(context.applicationContext).also { INSTANCE = it }
        }
    }

    fun todayDateKey(): String = LocalDate.now().toString()
  }
}
