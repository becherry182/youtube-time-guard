package com.antigravity.youtubetimeguard.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.antigravity.youtubetimeguard.data.GuardConfig
import com.antigravity.youtubetimeguard.data.GuardRepository
import com.antigravity.youtubetimeguard.data.PinVerifyResult
import com.antigravity.youtubetimeguard.domain.EyeBreakSessionState
import com.antigravity.youtubetimeguard.domain.MathDifficulty
import com.antigravity.youtubetimeguard.domain.MonitoredApp
import com.antigravity.youtubetimeguard.permissions.PermissionHelper
import com.antigravity.youtubetimeguard.permissions.PermissionStatus
import com.antigravity.youtubetimeguard.service.YouTubeGuardService
import com.antigravity.youtubetimeguard.usage.DailyUsageRecord
import com.antigravity.youtubetimeguard.usage.TodayUsageSummary
import com.antigravity.youtubetimeguard.usage.UsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GuardUiState(
  val config: GuardConfig = GuardConfig(),
  val todaySummary: TodayUsageSummary = TodayUsageSummary(),
  val sevenDayHistory: List<DailyUsageRecord> = emptyList(),
  val permissions: PermissionStatus =
    PermissionStatus(
      hasUsageAccess = false,
      hasOverlayPermission = false,
      hasNotificationPermission = false,
    ),
  val isServiceRunning: Boolean = false,
  val eyeBreakState: EyeBreakSessionState = EyeBreakSessionState(),
  val isYouTubeInstalled: Boolean = true,
  val isYouTubeKidsInstalled: Boolean = false,
  val isParentSessionUnlocked: Boolean = false,
)

class GuardViewModel(application: Application) : AndroidViewModel(application) {
  private val appContext = application.applicationContext
  private val repository = GuardRepository.getInstance(appContext)
  private val usageTracker = UsageTracker(appContext)

  private val todaySummaryFlow = MutableStateFlow(TodayUsageSummary())
  private val historyFlow = MutableStateFlow<List<DailyUsageRecord>>(emptyList())
  private val permissionsFlow = MutableStateFlow(PermissionHelper.checkAll(appContext))
  private val parentUnlockedFlow = MutableStateFlow(false)
  private val installedAppsFlow =
    MutableStateFlow(
      MonitoredApp.isPackageInstalled(appContext, MonitoredApp.YOUTUBE.packageName) to
        MonitoredApp.isPackageInstalled(appContext, MonitoredApp.YOUTUBE_KIDS.packageName)
    )

  val uiState: StateFlow<GuardUiState> =
    combine(
        repository.configFlow,
        todaySummaryFlow,
        historyFlow,
        permissionsFlow,
        parentUnlockedFlow,
      ) { config, summary, history, perms, unlocked ->
        GuardUiState(
          config = config,
          todaySummary = summary,
          sevenDayHistory = history,
          permissions = perms,
          isParentSessionUnlocked = unlocked,
        )
      }
      .combine(YouTubeGuardService.isRunning) { state, running ->
        state.copy(isServiceRunning = running)
      }
      .combine(YouTubeGuardService.eyeBreakState) { state, eyeState ->
        state.copy(eyeBreakState = eyeState)
      }
      .combine(installedAppsFlow) { state, (ytInstalled, kidsInstalled) ->
        state.copy(
          isYouTubeInstalled = ytInstalled,
          isYouTubeKidsInstalled = kidsInstalled,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GuardUiState(config = repository.currentConfig),
      )

  init {
    refreshAll()
    viewModelScope.launch {
      while (isActive) {
        delay(4_000L)
        refreshUsageOnly()
      }
    }
  }

  fun refreshAll() {
    permissionsFlow.value = PermissionHelper.checkAll(appContext)
    installedAppsFlow.value =
      MonitoredApp.isPackageInstalled(appContext, MonitoredApp.YOUTUBE.packageName) to
        MonitoredApp.isPackageInstalled(appContext, MonitoredApp.YOUTUBE_KIDS.packageName)
    YouTubeGuardService.syncServiceState(appContext)
    viewModelScope.launch {
      val cfg = repository.currentConfig
      val (today, history) =
        withContext(Dispatchers.IO) {
          usageTracker.getTodaySummary(cfg) to usageTracker.getSevenDayHistory(cfg)
        }
      todaySummaryFlow.value = today
      historyFlow.value = history
    }
  }

  private suspend fun refreshUsageOnly() {
    val cfg = repository.currentConfig
    val today = withContext(Dispatchers.IO) { usageTracker.getTodaySummary(cfg) }
    todaySummaryFlow.value = today
  }

  fun completeInitialSetup(pin: String, initialDailyLimitMinutes: Int): Boolean {
    val ok = repository.setupOrUpdatePin(pin)
    if (ok) {
      repository.updateDailyLimit(initialDailyLimitMinutes)
      repository.setMonitoringEnabled(true)
      refreshAll()
    }
    return ok
  }

  fun verifyParentPin(pin: String, unlockParentSession: Boolean = false): PinVerifyResult {
    val result = repository.verifyPin(pin)
    if (result is PinVerifyResult.Success && unlockParentSession) {
      parentUnlockedFlow.value = true
    }
    return result
  }

  fun lockParentSession() {
    parentUnlockedFlow.value = false
  }

  fun changeParentPin(newPin: String): Boolean {
    return repository.setupOrUpdatePin(newPin)
  }

  fun setMonitoringEnabled(enabled: Boolean) {
    repository.setMonitoringEnabled(enabled)
    YouTubeGuardService.syncServiceState(appContext)
    refreshAll()
  }

  fun updateDailyLimit(minutes: Int) {
    repository.updateDailyLimit(minutes)
    refreshAll()
  }

  fun updateEarlyWarningMinutes(minutes: Int) {
    repository.updateEarlyWarningMinutes(minutes)
  }

  fun updateMonitoredApps(youtube: Boolean, youtubeKids: Boolean) {
    repository.updateMonitoredApps(youtube, youtubeKids)
    refreshAll()
  }

  fun updateEyeBreakConfig(enabled: Boolean, intervalMinutes: Int, durationSeconds: Int) {
    repository.updateEyeBreakConfig(enabled, intervalMinutes, durationSeconds)
  }

  fun updateMathBonusConfig(
    allowMathBonus: Boolean,
    bonusMinutes: Int,
    maxPerDay: Int,
    difficulty: MathDifficulty,
  ) {
    repository.updateMathBonusConfig(allowMathBonus, bonusMinutes, maxPerDay, difficulty)
  }

  fun grantBonusMinutesWithPin(pin: String, extraMinutes: Int): PinVerifyResult {
    val res = repository.verifyPin(pin)
    if (res is PinVerifyResult.Success) {
      repository.grantParentBonusMinutes(extraMinutes)
      refreshAll()
    }
    return res
  }

  fun claimMathBonus(): Boolean {
    val claimed = repository.claimMathBonusToday()
    if (claimed) {
      refreshAll()
    }
    return claimed
  }

  fun resetTodayBonus() {
    repository.resetBonusMinutesToday()
    refreshAll()
  }
}
