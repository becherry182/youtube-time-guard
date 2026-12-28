package com.antigravity.youtubetimeguard.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.antigravity.youtubetimeguard.R
import com.antigravity.youtubetimeguard.data.GuardRepository
import com.antigravity.youtubetimeguard.data.PinVerifyResult
import com.antigravity.youtubetimeguard.permissions.PermissionHelper
import com.antigravity.youtubetimeguard.ui.theme.YouTubeTimeGuardTheme

class OverlayWindowController(
  context: Context,
  private val onSkipEyeBreakApproved: () -> Unit,
  private val onBonusTimeGranted: () -> Unit,
  private val onRemoteLockClearedByPin: (pin: String) -> Unit = {},
) {
  private val appContext = context.applicationContext
  private val themedContext = ContextThemeWrapper(appContext, R.style.Theme_YouTubeTimeGuard)
  private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
  private val repository = GuardRepository.getInstance(appContext)
  private val mainHandler = Handler(Looper.getMainLooper())

  private var composeView: ComposeView? = null
  private var lifecycleOwner: OverlayComposeLifecycleOwner? = null
  private val displayState = mutableStateOf(OverlayDisplayState())

  val isShowing: Boolean
    get() = composeView != null

  fun showOrUpdate(newState: OverlayDisplayState) {
    mainHandler.post {
      if (!PermissionHelper.hasOverlayPermission(appContext)) {
        hideInternal()
        return@post
      }
      displayState.value = newState
      if (composeView != null) {
        return@post
      }

      val owner = OverlayComposeLifecycleOwner()
      owner.onCreate()

      val view =
        ComposeView(themedContext).apply {
          setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
          owner.attachToView(this)
          setContent {
            val config by repository.configFlow.collectAsState()
            YouTubeTimeGuardTheme {
              LockOverlayScreen(
                state = displayState.value,
                config = config,
                onExitHome = {
                  PermissionHelper.navigateToHomeLauncher(appContext)
                  hideInternal()
                },
                onVerifyPinAndGrantBonus = { pin, bonusMinutes ->
                  val res = repository.verifyPin(pin)
                  if (res is PinVerifyResult.Success) {
                    repository.grantParentBonusMinutes(bonusMinutes)
                    onBonusTimeGranted()
                    hideInternal()
                  }
                  res
                },
                onVerifyPinAndSkipEyeBreak = { pin ->
                  val res = repository.verifyPin(pin)
                  if (res is PinVerifyResult.Success) {
                    onSkipEyeBreakApproved()
                    hideInternal()
                  }
                  res
                },
                onVerifyPinAndUnlockRemote = { pin ->
                  val res = repository.verifyPin(pin)
                  if (res is PinVerifyResult.Success) {
                    repository.clearRemoteLockLocallyByParentPin()
                    onRemoteLockClearedByPin(pin)
                    hideInternal()
                  }
                  res
                },
                onCompleteMathBonus = {
                  val claimed = repository.claimMathBonusToday()
                  if (claimed) {
                    onBonusTimeGranted()
                    hideInternal()
                  }
                  claimed
                },
              )
            }
          }
        }

      val layoutParams =
        WindowManager.LayoutParams(
          WindowManager.LayoutParams.MATCH_PARENT,
          WindowManager.LayoutParams.MATCH_PARENT,
          WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
          PixelFormat.TRANSLUCENT,
        ).apply {
          gravity = Gravity.CENTER
        }

      try {
        windowManager.addView(view, layoutParams)
        composeView = view
        lifecycleOwner = owner
      } catch (_: Exception) {
        owner.onDestroy()
      }
    }
  }

  fun hide() {
    mainHandler.post { hideInternal() }
  }

  private fun hideInternal() {
    val view = composeView ?: return
    composeView = null
    try {
      windowManager.removeViewImmediate(view)
    } catch (_: Exception) {
      // View may already be detached
    }
    lifecycleOwner?.onDestroy()
    lifecycleOwner = null
  }
}
