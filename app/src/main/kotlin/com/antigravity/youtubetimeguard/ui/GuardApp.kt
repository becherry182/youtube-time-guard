package com.antigravity.youtubetimeguard.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.antigravity.youtubetimeguard.permissions.PermissionHelper
import com.antigravity.youtubetimeguard.remote.DeviceRole
import com.antigravity.youtubetimeguard.service.LockScreenActivity
import com.antigravity.youtubetimeguard.ui.dashboard.DashboardScreen
import com.antigravity.youtubetimeguard.ui.onboarding.PinSetupScreen
import com.antigravity.youtubetimeguard.ui.onboarding.RoleSelectionScreen
import com.antigravity.youtubetimeguard.ui.remote.RemoteParentScreen
import com.antigravity.youtubetimeguard.ui.settings.ParentSettingsScreen
import com.antigravity.youtubetimeguard.ui.stats.StatsScreen

enum class AppTab(
  val titleVi: String,
  val icon: ImageVector,
) {
  DASHBOARD("Tổng quan", Icons.Filled.Dashboard),
  STATS("Thống kê", Icons.Filled.BarChart),
  PARENT("Phụ huynh", Icons.Filled.AdminPanelSettings),
}

@Composable
fun GuardApp() {
  val context = LocalContext.current
  val app = context.applicationContext as android.app.Application
  val viewModel: GuardViewModel =
    viewModel(
      factory = androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
    )
  val lifecycleOwner = LocalLifecycleOwner.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val remoteParentState by viewModel.remoteParentState.collectAsStateWithLifecycle()

  val notificationPermLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
      onResult = { viewModel.refreshAll() },
    )

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> viewModel.refreshAll()
        Lifecycle.Event.ON_STOP -> viewModel.lockParentSession()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // 1. Choose Child Device vs Parent Remote Control Device on first launch
  if (uiState.config.deviceRole == DeviceRole.UNSET) {
    RoleSelectionScreen(
      onSelectRole = { role -> viewModel.selectDeviceRole(role) }
    )
    return
  }

  // 2. Parent Remote Control Device Mode
  if (uiState.config.deviceRole == DeviceRole.PARENT) {
    RemoteParentScreen(
      state = remoteParentState,
      onConnect = { code, pin -> viewModel.connectToChildDevice(code, pin) },
      onRefresh = { viewModel.refreshLinkedChildStatus() },
      onSendLock = { locked, msg -> viewModel.sendRemoteLockCommand(locked, msg) },
      onDisconnect = { viewModel.disconnectParentDevice() },
      onSwitchToChildMode = { viewModel.selectDeviceRole(DeviceRole.CHILD) },
    )
    return
  }

  // 3. Child Device initial Parent PIN Setup
  if (!uiState.config.isPinSet) {
    PinSetupScreen(
      onCompleteSetup = { pin, dailyLimit ->
        viewModel.completeInitialSetup(pin, dailyLimit)
      },
      onBackToRoleSelect = { viewModel.selectDeviceRole(DeviceRole.UNSET) },
    )
    return
  }

  // 4. Child Device Main 3-Tab Experience
  var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }

  Scaffold(
    bottomBar = {
      NavigationBar {
        AppTab.entries.forEach { tab ->
          NavigationBarItem(
            selected = currentTab == tab,
            onClick = {
              if (currentTab == AppTab.PARENT && tab != AppTab.PARENT) {
                viewModel.lockParentSession()
              }
              currentTab = tab
            },
            icon = { Icon(imageVector = tab.icon, contentDescription = tab.titleVi) },
            label = { Text(tab.titleVi) },
          )
        }
      }
    }
  ) { innerPadding ->
    when (currentTab) {
      AppTab.DASHBOARD -> {
        DashboardScreen(
          uiState = uiState,
          modifier = Modifier.padding(innerPadding),
          onRequestUsagePermission = { PermissionHelper.openUsageAccessSettings(context) },
          onRequestOverlayPermission = { PermissionHelper.openOverlaySettings(context) },
          onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          },
          onGrantBonusWithPin = { pin, extraMins ->
            viewModel.grantBonusMinutesWithPin(pin, extraMins)
          },
          onClaimMathBonus = { viewModel.claimMathBonus() },
          onPreviewOverlay = { mode ->
            context.startActivity(LockScreenActivity.createPreviewIntent(context, mode))
          },
        )
      }

      AppTab.STATS -> {
        StatsScreen(
          history = uiState.sevenDayHistory,
          dailyLimitMinutes = uiState.config.dailyLimitMinutes,
          hasUsagePermission = uiState.permissions.hasUsageAccess,
          modifier = Modifier.padding(innerPadding),
        )
      }

      AppTab.PARENT -> {
        ParentSettingsScreen(
          config = uiState.config,
          isUnlocked = uiState.isParentSessionUnlocked,
          modifier = Modifier.padding(innerPadding),
          onUnlockWithPin = { pin ->
            viewModel.verifyParentPin(pin, unlockParentSession = true)
          },
          onLockNow = { viewModel.lockParentSession() },
          onToggleMonitoring = { viewModel.setMonitoringEnabled(it) },
          onUpdateDailyLimit = { viewModel.updateDailyLimit(it) },
          onUpdateEarlyWarning = { viewModel.updateEarlyWarningMinutes(it) },
          onUpdateMonitoredApps = { yt, kids -> viewModel.updateMonitoredApps(yt, kids) },
          onUpdateEyeBreak = { enabled, intervalMin, durSec ->
            viewModel.updateEyeBreakConfig(enabled, intervalMin, durSec)
          },
          onUpdateMathBonus = { allow, mins, maxPerDay, diff ->
            viewModel.updateMathBonusConfig(allow, mins, maxPerDay, diff)
          },
          onChangePin = { viewModel.changeParentPin(it) },
          onResetTodayBonus = { viewModel.resetTodayBonus() },
          onSwitchToParentRemoteMode = { viewModel.selectDeviceRole(DeviceRole.PARENT) },
        )
      }
    }
  }
}
