package com.antigravity.youtubetimeguard.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.antigravity.youtubetimeguard.data.GuardRepository
import com.antigravity.youtubetimeguard.domain.ContinuousSessionTracker
import com.antigravity.youtubetimeguard.domain.EyeBreakSessionState
import com.antigravity.youtubetimeguard.domain.MonitoredApp
import com.antigravity.youtubetimeguard.overlay.OverlayDisplayState
import com.antigravity.youtubetimeguard.overlay.OverlayMode
import com.antigravity.youtubetimeguard.overlay.OverlayWindowController
import com.antigravity.youtubetimeguard.permissions.PermissionHelper
import com.antigravity.youtubetimeguard.remote.ChildSyncPayload
import com.antigravity.youtubetimeguard.remote.DeviceRole
import com.antigravity.youtubetimeguard.remote.RemoteResult
import com.antigravity.youtubetimeguard.remote.RemoteSyncClient
import com.antigravity.youtubetimeguard.usage.UsageTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class YouTubeGuardService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var monitorJob: Job? = null

  private lateinit var repository: GuardRepository
  private lateinit var usageTracker: UsageTracker
  private lateinit var powerManager: PowerManager
  private lateinit var overlayController: OverlayWindowController

  private var lastNotifiedStatusMinute: Int = -1
  private var lastNotifiedRemoteLocked: Boolean = false
  private var lastEyeBreakNotifiedActive: Boolean = false
  private var lastKnownForegroundPkg: String? = null
  private var lastCloudSyncEpochMs: Long = 0L

  override fun onCreate() {
    super.onCreate()
    repository = GuardRepository.getInstance(this)
    usageTracker = UsageTracker(this)
    powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
    overlayController =
      OverlayWindowController(
        context = this,
        onSkipEyeBreakApproved = { sessionTracker.skipActiveBreakByParent() },
        onBonusTimeGranted = { lastNotifiedStatusMinute = -1 },
        onRemoteLockClearedByPin = { pin ->
          val cfg = repository.currentConfig
          if (cfg.pairCode.length == 6 && cfg.childDeviceToken.length >= 16) {
            serviceScope.launch(Dispatchers.IO) {
              RemoteSyncClient.acknowledgeLocalPinUnlock(cfg.pairCode, cfg.childDeviceToken, pin)
            }
          }
        },
      )
    _isRunning.value = true
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      stopGuardService()
      return START_NOT_STICKY
    }

    val config = repository.currentConfig
    val summary = usageTracker.getTodaySummary(config)
    val notification =
      NotificationHelper.buildOngoingMonitorNotification(
        context = this,
        watchedMinutes = summary.watchedMinutes,
        limitMinutes = config.effectiveDailyLimitMinutes,
        remainingMinutes = summary.remainingMinutesCeil,
        isRemoteLocked = config.isRemoteLocked,
      )

    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        startForeground(
          NotificationHelper.NOTIFICATION_ID_MONITOR,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
      } else {
        startForeground(NotificationHelper.NOTIFICATION_ID_MONITOR, notification)
      }
    } catch (_: Exception) {
      stopGuardService()
      return START_NOT_STICKY
    }

    startMonitoringLoopIfNeeded()
    return START_STICKY
  }

  private fun startMonitoringLoopIfNeeded() {
    if (monitorJob?.isActive == true) return
    monitorJob =
      serviceScope.launch {
        while (isActive) {
          var config = repository.currentConfig
          if (
            config.deviceRole != DeviceRole.CHILD ||
              !config.isMonitoringEnabled ||
              !config.isPinSet
          ) {
            overlayController.hide()
            stopGuardService()
            break
          }

          val isScreenOn = powerManager.isInteractive
          val summary = usageTracker.getTodaySummary(config)

          if (!isScreenOn) {
            lastKnownForegroundPkg = null
            overlayController.hide()
            // Still sync heartbeat every 20s while screen is off so parent sees online status & can pre-lock
            syncWithCloudIfDue(
              config = config,
              summary = summary,
              isWatchingYouTubeNow = false,
              activeAppName = "",
              isEyeBreakActive = false,
              intervalMs = IDLE_CLOUD_SYNC_INTERVAL_MS,
            )
            delay(IDLE_POLL_INTERVAL_MS)
            continue
          }

          val detectedPkg = usageTracker.getCurrentForegroundPackage()
          val foregroundPkg =
            if (detectedPkg != null) {
              lastKnownForegroundPkg = detectedPkg
              detectedPkg
            } else {
              lastKnownForegroundPkg
            }

          val monitoredPkgs = config.activeMonitoredPackages()
          val isWatchingYouTubeNow = foregroundPkg != null && foregroundPkg in monitoredPkgs
          val activeAppName = MonitoredApp.fromPackage(foregroundPkg)?.displayName ?: ""

          // Update Continuous Eye-Break Session Tracker
          val eyeState =
            sessionTracker.onTick(
              nowEpochMs = System.currentTimeMillis(),
              isWatchingMonitoredApp =
                isWatchingYouTubeNow && !summary.isLimitReached && !config.isRemoteLocked,
              eyeBreakEnabled = config.eyeBreakEnabled,
              intervalMinutes = config.eyeBreakIntervalMinutes,
              breakDurationSeconds = config.eyeBreakDurationSeconds,
            )
          _eyeBreakState.value = eyeState

          // Sync live status & pull remote lock commands from Cloud Run every 5s
          syncWithCloudIfDue(
            config = config,
            summary = summary,
            isWatchingYouTubeNow = isWatchingYouTubeNow,
            activeAppName = activeAppName,
            isEyeBreakActive = eyeState.isEyeBreakActive,
            intervalMs = ACTIVE_CLOUD_SYNC_INTERVAL_MS,
          )
          // Refresh config after potential remote lock update
          config = repository.currentConfig

          // Update ongoing notification if watched minute or remote lock state changed
          if (
            summary.watchedMinutes != lastNotifiedStatusMinute ||
              config.isRemoteLocked != lastNotifiedRemoteLocked
          ) {
            lastNotifiedStatusMinute = summary.watchedMinutes
            lastNotifiedRemoteLocked = config.isRemoteLocked
            try {
              val notificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
              notificationManager.notify(
                NotificationHelper.NOTIFICATION_ID_MONITOR,
                NotificationHelper.buildOngoingMonitorNotification(
                  context = this@YouTubeGuardService,
                  watchedMinutes = summary.watchedMinutes,
                  limitMinutes = config.effectiveDailyLimitMinutes,
                  remainingMinutes = summary.remainingMinutesCeil,
                  isRemoteLocked = config.isRemoteLocked,
                ),
              )
            } catch (_: Exception) {
              // Ignore OEM notification restrictions
            }
          }

          // Check Early Warning threshold
          val remainingMin = summary.remainingMinutesCeil
          if (
            !config.isRemoteLocked &&
              summary.hasUsagePermission &&
              remainingMin in 1..config.earlyWarningMinutes &&
              config.warningSentThresholdMinutes != config.effectiveDailyLimitMinutes
          ) {
            repository.markEarlyWarningSent(config.effectiveDailyLimitMinutes)
            NotificationHelper.sendEarlyWarningNotification(
              context = this@YouTubeGuardService,
              remainingMinutes = remainingMin,
            )
          }

          if (eyeState.isEyeBreakActive && !lastEyeBreakNotifiedActive) {
            lastEyeBreakNotifiedActive = true
            NotificationHelper.sendEyeBreakNotification(
              context = this@YouTubeGuardService,
              intervalMinutes = config.eyeBreakIntervalMinutes,
              breakSeconds = config.eyeBreakDurationSeconds,
            )
          } else if (!eyeState.isEyeBreakActive) {
            lastEyeBreakNotifiedActive = false
          }

          // Enforce Overlay: Priority 1 = Parent Remote Lock, Priority 2 = Daily Limit, Priority 3 = Eye Break
          if (isWatchingYouTubeNow && config.isRemoteLocked) {
            if (PermissionHelper.hasOverlayPermission(this@YouTubeGuardService)) {
              overlayController.showOrUpdate(
                OverlayDisplayState(
                  mode = OverlayMode.REMOTE_LOCKED,
                  watchedMinutes = summary.watchedMinutes,
                  limitMinutes = config.effectiveDailyLimitMinutes,
                  youtubeMinutes = (summary.youtubeMs / 60_000L).toInt(),
                  youtubeKidsMinutes = (summary.youtubeKidsMs / 60_000L).toInt(),
                  remoteLockMessage = config.remoteLockMessage,
                )
              )
            } else {
              NotificationHelper.sendRemoteLockNotification(
                context = this@YouTubeGuardService,
                parentMessage = config.remoteLockMessage,
              )
            }
          } else if (isWatchingYouTubeNow && summary.isLimitReached) {
            if (PermissionHelper.hasOverlayPermission(this@YouTubeGuardService)) {
              overlayController.showOrUpdate(
                OverlayDisplayState(
                  mode = OverlayMode.DAILY_LIMIT_REACHED,
                  watchedMinutes = summary.watchedMinutes,
                  limitMinutes = config.effectiveDailyLimitMinutes,
                  youtubeMinutes = (summary.youtubeMs / 60_000L).toInt(),
                  youtubeKidsMinutes = (summary.youtubeKidsMs / 60_000L).toInt(),
                )
              )
            } else {
              NotificationHelper.sendLimitReachedFallbackNotification(
                context = this@YouTubeGuardService,
                limitMinutes = config.effectiveDailyLimitMinutes,
              )
            }
          } else if (isWatchingYouTubeNow && eyeState.isEyeBreakActive) {
            if (PermissionHelper.hasOverlayPermission(this@YouTubeGuardService)) {
              overlayController.showOrUpdate(
                OverlayDisplayState(
                  mode = OverlayMode.EYE_BREAK,
                  watchedMinutes = summary.watchedMinutes,
                  limitMinutes = config.effectiveDailyLimitMinutes,
                  youtubeMinutes = (summary.youtubeMs / 60_000L).toInt(),
                  youtubeKidsMinutes = (summary.youtubeKidsMs / 60_000L).toInt(),
                  eyeBreakRemainingSeconds = eyeState.breakRemainingSeconds,
                )
              )
            }
          } else if (!isWatchingYouTubeNow && foregroundPkg != packageName) {
            overlayController.hide()
          }

          delay(ACTIVE_POLL_INTERVAL_MS)
        }
      }
  }

  private fun syncWithCloudIfDue(
    config: com.antigravity.youtubetimeguard.data.GuardConfig,
    summary: com.antigravity.youtubetimeguard.usage.TodayUsageSummary,
    isWatchingYouTubeNow: Boolean,
    activeAppName: String,
    isEyeBreakActive: Boolean,
    intervalMs: Long,
  ) {
    val nowMs = System.currentTimeMillis()
    if (nowMs - lastCloudSyncEpochMs < intervalMs) return
    if (config.pairCode.length != 6 || config.childDeviceToken.length < 16 || !config.isPinSet) {
      return
    }
    lastCloudSyncEpochMs = nowMs

    val payload =
      ChildSyncPayload(
        pairCode = config.pairCode,
        childToken = config.childDeviceToken,
        pinSalt = config.pinSalt,
        pinHash = config.pinHash,
        childName = config.childDisplayName,
        youtubeMinutes = (summary.youtubeMs / 60_000L).toInt(),
        youtubeKidsMinutes = (summary.youtubeKidsMs / 60_000L).toInt(),
        watchedMinutes = summary.watchedMinutes,
        dailyLimitMinutes = config.dailyLimitMinutes,
        bonusMinutesToday = config.bonusMinutesToday,
        effectiveLimitMinutes = config.effectiveDailyLimitMinutes,
        isWatchingYouTube = isWatchingYouTubeNow,
        activeAppName = activeAppName,
        isDailyLimitReached = summary.isLimitReached,
        isEyeBreakActive = isEyeBreakActive,
      )

    serviceScope.launch(Dispatchers.IO) {
      when (val res = RemoteSyncClient.syncChildState(payload)) {
        is RemoteResult.Success -> {
          val newlyLocked =
            repository.applyRemoteLockStateFromServer(
              remoteLocked = res.data.remoteLocked,
              message = res.data.remoteLockMessage,
              lockedAtMs = res.data.remoteLockedAtMs,
              commandVersion = res.data.commandVersion,
            )
          if (newlyLocked) {
            NotificationHelper.sendRemoteLockNotification(
              context = this@YouTubeGuardService,
              parentMessage = res.data.remoteLockMessage,
            )
          }
        }
        is RemoteResult.Error -> {
          // Offline / transient network error: keep enforcing last known remote lock state locally
        }
      }
    }
  }

  private fun stopGuardService() {
    overlayController.hide()
    _isRunning.value = false
    try {
      stopForeground(STOP_FOREGROUND_REMOVE)
    } catch (_: Exception) {
      // Service may not be in foreground state
    }
    stopSelf()
  }

  override fun onDestroy() {
    overlayController.hide()
    _isRunning.value = false
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    private const val ACTION_START = "com.antigravity.youtubetimeguard.ACTION_START_GUARD"
    private const val ACTION_STOP = "com.antigravity.youtubetimeguard.ACTION_STOP_GUARD"

    private const val ACTIVE_POLL_INTERVAL_MS = 2_500L
    private const val IDLE_POLL_INTERVAL_MS = 10_000L
    private const val ACTIVE_CLOUD_SYNC_INTERVAL_MS = 4_500L
    private const val IDLE_CLOUD_SYNC_INTERVAL_MS = 20_000L

    private val sessionTracker = ContinuousSessionTracker()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _eyeBreakState = MutableStateFlow(EyeBreakSessionState())
    val eyeBreakState: StateFlow<EyeBreakSessionState> = _eyeBreakState.asStateFlow()

    fun skipCurrentEyeBreak() {
      sessionTracker.skipActiveBreakByParent()
      _eyeBreakState.value = EyeBreakSessionState()
    }

    fun syncServiceState(context: Context) {
      val appContext = context.applicationContext
      val repo = GuardRepository.getInstance(appContext)
      val cfg = repo.currentConfig
      try {
        if (
          cfg.deviceRole == DeviceRole.CHILD &&
            cfg.isPinSet &&
            cfg.isMonitoringEnabled &&
            PermissionHelper.hasUsageStatsPermission(appContext)
        ) {
          val intent =
            Intent(appContext, YouTubeGuardService::class.java).apply { action = ACTION_START }
          ContextCompat.startForegroundService(appContext, intent)
        } else if (_isRunning.value) {
          val intent =
            Intent(appContext, YouTubeGuardService::class.java).apply { action = ACTION_STOP }
          appContext.startService(intent)
        }
      } catch (_: Exception) {
        // Safely handle ForegroundServiceStartNotAllowedException on Android 12+ background starts
      }
    }
  }
}
