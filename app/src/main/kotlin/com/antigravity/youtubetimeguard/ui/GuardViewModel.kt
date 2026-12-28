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
import com.antigravity.youtubetimeguard.remote.ChildSyncPayload
import com.antigravity.youtubetimeguard.remote.DeviceRole
import com.antigravity.youtubetimeguard.remote.PairingCodeGenerator
import com.antigravity.youtubetimeguard.remote.RemoteResult
import com.antigravity.youtubetimeguard.remote.RemoteSyncClient
import com.antigravity.youtubetimeguard.service.YouTubeGuardService
import com.antigravity.youtubetimeguard.ui.remote.RemoteParentUiState
import com.antigravity.youtubetimeguard.usage.DailyUsageRecord
import com.antigravity.youtubetimeguard.usage.TodayUsageSummary
import com.antigravity.youtubetimeguard.usage.UsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

  private val _remoteParentState =
    MutableStateFlow(
      RemoteParentUiState(
        linkedPairCode = repository.currentConfig.parentLinkedPairCode,
        isLinked = repository.currentConfig.hasLinkedChildInParentMode,
      )
    )
  val remoteParentState: StateFlow<RemoteParentUiState> = _remoteParentState.asStateFlow()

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
        if (repository.currentConfig.deviceRole == DeviceRole.CHILD) {
          refreshUsageOnly()
        }
      }
    }
  }

  fun selectDeviceRole(role: DeviceRole) {
    repository.setDeviceRole(role)
    parentUnlockedFlow.value = false
    YouTubeGuardService.syncServiceState(appContext)
    if (role == DeviceRole.PARENT) {
      val cfg = repository.currentConfig
      _remoteParentState.value =
        RemoteParentUiState(
          linkedPairCode = cfg.parentLinkedPairCode,
          isLinked = cfg.hasLinkedChildInParentMode,
        )
      if (cfg.hasLinkedChildInParentMode) {
        refreshLinkedChildStatus()
      }
    } else if (role == DeviceRole.CHILD) {
      refreshAll()
    }
  }

  fun refreshAll() {
    val cfg = repository.currentConfig
    permissionsFlow.value = PermissionHelper.checkAll(appContext)
    installedAppsFlow.value =
      MonitoredApp.isPackageInstalled(appContext, MonitoredApp.YOUTUBE.packageName) to
        MonitoredApp.isPackageInstalled(appContext, MonitoredApp.YOUTUBE_KIDS.packageName)
    YouTubeGuardService.syncServiceState(appContext)

    if (cfg.deviceRole == DeviceRole.CHILD) {
      viewModelScope.launch {
        val (today, history) =
          withContext(Dispatchers.IO) {
            usageTracker.getTodaySummary(cfg) to usageTracker.getSevenDayHistory(cfg)
          }
        todaySummaryFlow.value = today
        historyFlow.value = history
        if (cfg.isPinSet) {
          syncChildToCloud(cfg, today)
        }
      }
    } else if (cfg.deviceRole == DeviceRole.PARENT && cfg.hasLinkedChildInParentMode) {
      refreshLinkedChildStatus()
    }
  }

  private suspend fun refreshUsageOnly() {
    val cfg = repository.currentConfig
    val today = withContext(Dispatchers.IO) { usageTracker.getTodaySummary(cfg) }
    todaySummaryFlow.value = today
    // If service isn't running yet (e.g. before permissions are granted), keep syncing from UI
    if (cfg.isPinSet && !YouTubeGuardService.isRunning.value) {
      syncChildToCloud(cfg, today)
    }
  }

  private suspend fun syncChildToCloud(cfg: GuardConfig, summary: TodayUsageSummary) {
    if (cfg.pairCode.length != 6 || cfg.childDeviceToken.length < 16 || !cfg.isPinSet) return
    val payload =
      ChildSyncPayload(
        pairCode = cfg.pairCode,
        childToken = cfg.childDeviceToken,
        pinSalt = cfg.pinSalt,
        pinHash = cfg.pinHash,
        childName = cfg.childDisplayName,
        youtubeMinutes = (summary.youtubeMs / 60_000L).toInt(),
        youtubeKidsMinutes = (summary.youtubeKidsMs / 60_000L).toInt(),
        watchedMinutes = summary.watchedMinutes,
        dailyLimitMinutes = cfg.dailyLimitMinutes,
        bonusMinutesToday = cfg.bonusMinutesToday,
        effectiveLimitMinutes = cfg.effectiveDailyLimitMinutes,
        isWatchingYouTube = false,
        activeAppName = "",
        isDailyLimitReached = summary.isLimitReached,
        isEyeBreakActive = YouTubeGuardService.eyeBreakState.value.isEyeBreakActive,
      )
    val res = withContext(Dispatchers.IO) { RemoteSyncClient.syncChildState(payload) }
    if (res is RemoteResult.Success) {
      repository.applyRemoteLockStateFromServer(
        remoteLocked = res.data.remoteLocked,
        message = res.data.remoteLockMessage,
        lockedAtMs = res.data.remoteLockedAtMs,
        commandVersion = res.data.commandVersion,
      )
    }
  }

  fun connectToChildDevice(pairCodeRaw: String, pin: String) {
    val pairCode = PairingCodeGenerator.normalize(pairCodeRaw)
    if (!PairingCodeGenerator.isValidCode(pairCode)) {
      _remoteParentState.value =
        _remoteParentState.value.copy(
          errorMessage = "Mã ghép nối chưa hợp lệ (phải gồm 6 ký tự trên máy con)."
        )
      return
    }
    _remoteParentState.value =
      _remoteParentState.value.copy(isLoading = true, errorMessage = null, actionFeedback = null)

    viewModelScope.launch {
      when (
        val res = withContext(Dispatchers.IO) { RemoteSyncClient.fetchParentStatus(pairCode, pin) }
      ) {
        is RemoteResult.Success -> {
          repository.saveParentLinkedChild(pairCode, pin)
          _remoteParentState.value =
            RemoteParentUiState(
              linkedPairCode = pairCode,
              isLinked = true,
              isLoading = false,
              status = res.data,
              actionFeedback = "Đã kết nối thành công tới ${res.data.childName}!",
            )
        }
        is RemoteResult.Error -> {
          _remoteParentState.value =
            _remoteParentState.value.copy(
              isLoading = false,
              errorMessage = res.messageVi,
            )
        }
      }
    }
  }

  fun refreshLinkedChildStatus() {
    val cfg = repository.currentConfig
    if (!cfg.hasLinkedChildInParentMode) return

    viewModelScope.launch {
      val current = _remoteParentState.value
      if (current.status == null) {
        _remoteParentState.value = current.copy(isLoading = true)
      }
      when (
        val res =
          withContext(Dispatchers.IO) {
            RemoteSyncClient.fetchParentStatus(cfg.parentLinkedPairCode, cfg.parentLinkedPin)
          }
      ) {
        is RemoteResult.Success -> {
          _remoteParentState.value =
            _remoteParentState.value.copy(
              linkedPairCode = cfg.parentLinkedPairCode,
              isLinked = true,
              isLoading = false,
              status = res.data,
              errorMessage = null,
            )
        }
        is RemoteResult.Error -> {
          _remoteParentState.value =
            _remoteParentState.value.copy(
              isLoading = false,
              errorMessage = res.messageVi,
            )
        }
      }
    }
  }

  fun sendRemoteLockCommand(locked: Boolean, message: String) {
    val cfg = repository.currentConfig
    if (!cfg.hasLinkedChildInParentMode) return

    _remoteParentState.value =
      _remoteParentState.value.copy(
        isSendingCommand = true,
        errorMessage = null,
        actionFeedback = null,
      )

    viewModelScope.launch {
      when (
        val res =
          withContext(Dispatchers.IO) {
            RemoteSyncClient.setRemoteLock(
              pairCode = cfg.parentLinkedPairCode,
              pin = cfg.parentLinkedPin,
              locked = locked,
              message = message,
            )
          }
      ) {
        is RemoteResult.Success -> {
          val feedback =
            if (locked) {
              "Đã gửi lệnh KHÓA YouTube tới máy con! Hiệu lực trong vài giây."
            } else {
              "Đã gửi lệnh MỞ KHÓA YouTube tới máy con."
            }
          _remoteParentState.value =
            _remoteParentState.value.copy(
              isSendingCommand = false,
              status = res.data,
              errorMessage = null,
              actionFeedback = feedback,
            )
        }
        is RemoteResult.Error -> {
          _remoteParentState.value =
            _remoteParentState.value.copy(
              isSendingCommand = false,
              errorMessage = res.messageVi,
            )
        }
      }
    }
  }

  fun disconnectParentDevice() {
    repository.clearParentLinkedChild()
    _remoteParentState.value = RemoteParentUiState(isLinked = false)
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
    val ok = repository.setupOrUpdatePin(newPin)
    if (ok) {
      refreshAll()
    }
    return ok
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
