package com.antigravity.youtubetimeguard.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.antigravity.youtubetimeguard.data.GuardRepository
import com.antigravity.youtubetimeguard.data.PinVerifyResult
import com.antigravity.youtubetimeguard.overlay.LockOverlayScreen
import com.antigravity.youtubetimeguard.overlay.OverlayDisplayState
import com.antigravity.youtubetimeguard.overlay.OverlayMode
import com.antigravity.youtubetimeguard.permissions.PermissionHelper
import com.antigravity.youtubetimeguard.ui.theme.YouTubeTimeGuardTheme
import com.antigravity.youtubetimeguard.usage.UsageTracker
import kotlinx.coroutines.delay

class LockScreenActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val isPreview = intent.getBooleanExtra(EXTRA_IS_PREVIEW, false)
    val modeName = intent.getStringExtra(EXTRA_MODE) ?: OverlayMode.DAILY_LIMIT_REACHED.name
    val overlayMode =
      OverlayMode.entries.firstOrNull { it.name == modeName } ?: OverlayMode.DAILY_LIMIT_REACHED

    onBackPressedDispatcher.addCallback(
      this,
      object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
          if (isPreview) {
            finish()
          } else {
            PermissionHelper.navigateToHomeLauncher(this@LockScreenActivity)
            finish()
          }
        }
      },
    )

    val repository = GuardRepository.getInstance(this)
    val usageTracker = UsageTracker(this)
    val summary = usageTracker.getTodaySummary()

    setContent {
      val config by repository.configFlow.collectAsState()
      var previewCountdown by remember { mutableIntStateOf(config.eyeBreakDurationSeconds) }

      LaunchedEffect(overlayMode, isPreview) {
        if (overlayMode == OverlayMode.EYE_BREAK && isPreview) {
          while (previewCountdown > 0) {
            delay(1000L)
            previewCountdown -= 1
          }
        }
      }

      val state =
        OverlayDisplayState(
          mode = overlayMode,
          watchedMinutes =
            if (isPreview && summary.watchedMinutes == 0) config.effectiveDailyLimitMinutes
            else summary.watchedMinutes,
          limitMinutes = config.effectiveDailyLimitMinutes,
          youtubeMinutes =
            if (isPreview && summary.watchedMinutes == 0) (config.effectiveDailyLimitMinutes * 2) / 3
            else (summary.youtubeMs / 60_000L).toInt(),
          youtubeKidsMinutes =
            if (isPreview && summary.watchedMinutes == 0) config.effectiveDailyLimitMinutes / 3
            else (summary.youtubeKidsMs / 60_000L).toInt(),
          eyeBreakRemainingSeconds = previewCountdown,
          remoteLockMessage =
            if (isPreview && config.remoteLockMessage.isBlank()) "Đến giờ ngủ rồi con ơi! Mai xem tiếp nhé."
            else config.remoteLockMessage,
          isPreviewMode = isPreview,
        )

      YouTubeTimeGuardTheme {
        LockOverlayScreen(
          state = state,
          config = config,
          onExitHome = {
            if (isPreview) {
              finish()
            } else {
              PermissionHelper.navigateToHomeLauncher(this@LockScreenActivity)
              finish()
            }
          },
          onVerifyPinAndGrantBonus = { pin, bonusMinutes ->
            val res = repository.verifyPin(pin)
            if (res is PinVerifyResult.Success) {
              if (!isPreview) {
                repository.grantParentBonusMinutes(bonusMinutes)
              }
              finish()
            }
            res
          },
          onVerifyPinAndSkipEyeBreak = { pin ->
            val res = repository.verifyPin(pin)
            if (res is PinVerifyResult.Success) {
              if (!isPreview) {
                YouTubeGuardService.skipCurrentEyeBreak()
              }
              finish()
            }
            res
          },
          onVerifyPinAndUnlockRemote = { pin ->
            val res = repository.verifyPin(pin)
            if (res is PinVerifyResult.Success) {
              if (!isPreview) {
                repository.clearRemoteLockLocallyByParentPin()
                val cfg = repository.currentConfig
                if (cfg.pairCode.length == 6 && cfg.childDeviceToken.length >= 16) {
                  Thread {
                    com.antigravity.youtubetimeguard.remote.RemoteSyncClient
                      .acknowledgeLocalPinUnlock(cfg.pairCode, cfg.childDeviceToken, pin)
                  }.start()
                }
              }
              finish()
            }
            res
          },
          onCompleteMathBonus = {
            val ok = if (isPreview) true else repository.claimMathBonusToday()
            if (ok) finish()
            ok
          },
        )
      }
    }
  }

  companion object {
    private const val EXTRA_IS_PREVIEW = "extra_is_preview"
    private const val EXTRA_MODE = "extra_overlay_mode"

    fun createPreviewIntent(context: Context, mode: OverlayMode): Intent {
      return Intent(context, LockScreenActivity::class.java).apply {
        putExtra(EXTRA_IS_PREVIEW, true)
        putExtra(EXTRA_MODE, mode.name)
      }
    }
  }
}
