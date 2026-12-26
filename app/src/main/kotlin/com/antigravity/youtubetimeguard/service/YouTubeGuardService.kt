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
import com.antigravity.youtubetimeguard.overlay.OverlayDisplayState
import com.antigravity.youtubetimeguard.overlay.OverlayMode
import com.antigravity.youtubetimeguard.overlay.OverlayWindowController
import com.antigravity.youtubetimeguard.permissions.PermissionHelper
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
  private var lastEyeBreakNotifiedActive: Boolean = false
  private var lastKnownForegroundPkg: String? = null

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
          val config = repository.currentConfig
          if (!config.isMonitoringEnabled || !config.isPinSet) {
            overlayController.hide()
            stopGuardService()
            break
          }

          val isScreenOn = powerManager.isInteractive
          if (!isScreenOn) {
            lastKnownForegroundPkg = null
            overlayController.hide()
            delay(IDLE_POLL_INTERVAL_MS)
            continue
          }

          val summary = usageTracker.getTodaySummary(config)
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

          // Update ongoing notification once per watched minute change
          if (summary.watchedMinutes != lastNotifiedStatusMinute) {
            lastNotifiedStatusMinute = summary.watchedMinutes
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
                ),
              )
            } catch (_: Exception) {
              // Ignore notification update errors on restricted OEM states
            }
          }

          // Check Early Warning threshold
          val remainingMin = summary.remainingMinutesCeil
          if (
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

          // Update Continuous Eye-Break Session Tracker
          val eyeState =
            sessionTracker.onTick(
              nowEpochMs = System.currentTimeMillis(),
              isWatchingMonitoredApp = isWatchingYouTubeNow && !summary.isLimitReached,
              eyeBreakEnabled = config.eyeBreakEnabled,
              intervalMinutes = config.eyeBreakIntervalMinutes,
              breakDurationSeconds = config.eyeBreakDurationSeconds,
            )
          _eyeBreakState.value = eyeState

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

          // Enforce Overlay when watching YouTube / YouTube Kids
          if (isWatchingYouTubeNow && summary.isLimitReached) {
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
