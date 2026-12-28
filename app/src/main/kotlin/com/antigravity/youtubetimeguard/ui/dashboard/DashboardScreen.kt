package com.antigravity.youtubetimeguard.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlarm
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.youtubetimeguard.data.GuardConfig
import com.antigravity.youtubetimeguard.data.PinVerifyResult
import com.antigravity.youtubetimeguard.domain.MathChallengeGenerator
import com.antigravity.youtubetimeguard.overlay.OverlayMode
import com.antigravity.youtubetimeguard.permissions.PermissionStatus
import com.antigravity.youtubetimeguard.ui.GuardUiState
import com.antigravity.youtubetimeguard.ui.components.NumericKeypad
import com.antigravity.youtubetimeguard.ui.components.PinDotsIndicator
import com.antigravity.youtubetimeguard.ui.theme.DangerCoral
import com.antigravity.youtubetimeguard.ui.theme.SafeEmerald
import com.antigravity.youtubetimeguard.ui.theme.WarningAmber
import com.antigravity.youtubetimeguard.ui.theme.YouTubeKidsOrange
import com.antigravity.youtubetimeguard.ui.theme.YouTubeRed
import com.antigravity.youtubetimeguard.ui.theme.YouTubeTimeGuardTheme
import com.antigravity.youtubetimeguard.usage.TodayUsageSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
  uiState: GuardUiState,
  onRequestUsagePermission: () -> Unit,
  onRequestOverlayPermission: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onGrantBonusWithPin: (pin: String, extraMinutes: Int) -> PinVerifyResult,
  onClaimMathBonus: () -> Boolean,
  onPreviewOverlay: (OverlayMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showBonusSheet by remember { mutableStateOf(false) }
  var showMathSheet by remember { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Top Status Banner
    StatusHeaderCard(uiState = uiState)

    // Active Remote Lock Banner (if parent remotely locked this device)
    if (uiState.config.isRemoteLocked) {
      ActiveRemoteLockAlertCard(message = uiState.config.remoteLockMessage)
    }

    // System Permissions Checklist (shows prominently if missing, compact green badge if complete)
    PermissionsChecklistCard(
      permissions = uiState.permissions,
      onRequestUsage = onRequestUsagePermission,
      onRequestOverlay = onRequestOverlayPermission,
      onRequestNotification = onRequestNotificationPermission,
    )

    // Hero Watch-Time Circular Gauge
    WatchTimeGaugeCard(
      summary = uiState.todaySummary,
      config = uiState.config,
    )

    // Family Remote Pairing Code Card
    if (uiState.config.pairCode.length == 6) {
      ChildPairingCodeCard(
        pairCode = uiState.config.pairCode,
        lastSyncMs = uiState.config.lastRemoteSyncMs,
      )
    }

    // Per-App Breakdown: YouTube vs YouTube Kids
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      AppUsageMiniCard(
        modifier = Modifier.weight(1f),
        title = "YouTube",
        watchedMs = uiState.todaySummary.youtubeMs,
        isMonitored = uiState.config.monitorYouTube,
        isInstalled = uiState.isYouTubeInstalled,
        accentColor = YouTubeRed,
        isKids = false,
      )
      AppUsageMiniCard(
        modifier = Modifier.weight(1f),
        title = "YouTube Kids",
        watchedMs = uiState.todaySummary.youtubeKidsMs,
        isMonitored = uiState.config.monitorYouTubeKids,
        isInstalled = uiState.isYouTubeKidsInstalled,
        accentColor = YouTubeKidsOrange,
        isKids = true,
      )
    }

    // Continuous Session Eye-Break Progress Card
    if (uiState.config.eyeBreakEnabled) {
      EyeBreakStatusCard(uiState = uiState)
    }

    // Bonus Time & Overlay Preview Actions
    QuickActionsCard(
      config = uiState.config,
      onOpenPinBonus = { showBonusSheet = true },
      onOpenMathChallenge = { showMathSheet = true },
      onPreviewLimitOverlay = { onPreviewOverlay(OverlayMode.DAILY_LIMIT_REACHED) },
      onPreviewEyeBreakOverlay = { onPreviewOverlay(OverlayMode.EYE_BREAK) },
      onPreviewRemoteLockOverlay = { onPreviewOverlay(OverlayMode.REMOTE_LOCKED) },
    )
  }

  if (showBonusSheet) {
    ModalBottomSheet(onDismissRequest = { showBonusSheet = false }) {
      ParentBonusBottomSheet(
        onVerifyAndGrant = { pin, mins ->
          val res = onGrantBonusWithPin(pin, mins)
          if (res is PinVerifyResult.Success) {
            showBonusSheet = false
          }
          res
        }
      )
    }
  }

  if (showMathSheet) {
    ModalBottomSheet(onDismissRequest = { showMathSheet = false }) {
      MathChallengeBottomSheet(
        config = uiState.config,
        onSolvedAll = {
          val ok = onClaimMathBonus()
          if (ok) showMathSheet = false
          ok
        },
      )
    }
  }
}

@Composable
private fun StatusHeaderCard(uiState: GuardUiState) {
  val isFullyActive =
    uiState.config.isMonitoringEnabled && uiState.permissions.allEssentialGranted
  val badgeColor =
    when {
      !uiState.config.isMonitoringEnabled -> Color.Gray
      isFullyActive -> SafeEmerald
      else -> WarningAmber
    }
  val statusLabel =
    when {
      !uiState.config.isMonitoringEnabled -> "Đang tạm dừng giám sát"
      isFullyActive -> "Đang bảo vệ tự động"
      else -> "Cần cấp quyền để chặn tự động"
    }

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column {
      Text(
        text = "Quản Lý Giờ YouTube",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
      )
      Text(
        text = "Chế độ Phụ huynh • Bảo vệ bằng mã PIN",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Surface(
      color = badgeColor.copy(alpha = 0.14f),
      shape = RoundedCornerShape(50),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier.size(8.dp).clip(CircleShape).background(badgeColor)
        )
        Text(
          text = statusLabel,
          color = badgeColor,
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        )
      }
    }
  }
}

@Composable
private fun PermissionsChecklistCard(
  permissions: PermissionStatus,
  onRequestUsage: () -> Unit,
  onRequestOverlay: () -> Unit,
  onRequestNotification: () -> Unit,
) {
  if (permissions.allGranted) {
    Surface(
      color = SafeEmerald.copy(alpha = 0.12f),
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.CheckCircle,
          contentDescription = null,
          tint = SafeEmerald,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "Đã cấp đủ 3/3 quyền hệ thống (Đo thời gian, Màn hình chặn & Thông báo)",
          style = MaterialTheme.typography.bodySmall,
          color = SafeEmerald,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
    return
  }

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
      ),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.WarningAmber,
          contentDescription = null,
          tint = WarningAmber,
        )
        Text(
          text = "Cấp quyền hệ thống để ứng dụng hoạt động",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
      }

      PermissionRowItem(
        title = "1. Truy cập dữ liệu sử dụng",
        subtitle = "Đo chính xác số phút xem YouTube & YouTube Kids",
        granted = permissions.hasUsageAccess,
        onGrantClick = onRequestUsage,
      )
      PermissionRowItem(
        title = "2. Hiển thị trên ứng dụng khác",
        subtitle = "Bật màn hình khóa đè lên YouTube khi hết giờ",
        granted = permissions.hasOverlayPermission,
        onGrantClick = onRequestOverlay,
      )
      PermissionRowItem(
        title = "3. Gửi thông báo cảnh báo",
        subtitle = "Báo trước khi sắp hết giờ và nhắc nghỉ mắt",
        granted = permissions.hasNotificationPermission,
        onGrantClick = onRequestNotification,
      )
    }
  }
}

@Composable
private fun PermissionRowItem(
  title: String,
  subtitle: String,
  granted: Boolean,
  onGrantClick: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    if (granted) {
      Icon(
        imageVector = Icons.Filled.CheckCircle,
        contentDescription = "Đã cấp",
        tint = SafeEmerald,
      )
    } else {
      Button(
        onClick = onGrantClick,
        shape = RoundedCornerShape(12.dp),
      ) {
        Text("Cấp quyền", fontSize = 12.sp)
      }
    }
  }
}

@Composable
private fun WatchTimeGaugeCard(
  summary: TodayUsageSummary,
  config: GuardConfig,
) {
  val progress = summary.progressFraction
  val gaugeColor =
    when {
      summary.isLimitReached -> DangerCoral
      summary.remainingMinutesCeil <= config.earlyWarningMinutes -> WarningAmber
      else -> SafeEmerald
    }
  val trackColor = MaterialTheme.colorScheme.surfaceVariant

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier.size(210.dp),
        contentAlignment = Alignment.Center,
      ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
          val strokeWidth = 18.dp.toPx()
          val arcSize = Size(size.width, size.height)
          drawArc(
            color = trackColor,
            startAngle = 140f,
            sweepAngle = 260f,
            useCenter = false,
            topLeft = Offset.Zero,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )
          drawArc(
            color = gaugeColor,
            startAngle = 140f,
            sweepAngle = 260f * progress,
            useCenter = false,
            topLeft = Offset.Zero,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = if (summary.isLimitReached) "HẾT GIỜ" else "CÒN LẠI",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = gaugeColor,
          )
          Text(
            text =
              if (summary.isLimitReached) "0 phút"
              else formatDurationShortVi(summary.remainingMs),
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text = "Đã xem ${summary.watchedMinutes} / ${config.effectiveDailyLimitMinutes} phút",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (config.bonusMinutesToday > 0) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(50),
        ) {
          Text(
            text =
              "Giới hạn gốc ${config.dailyLimitMinutes}p + ${config.bonusMinutesToday}p thưởng hôm nay",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AppUsageMiniCard(
  title: String,
  watchedMs: Long,
  isMonitored: Boolean,
  isInstalled: Boolean,
  accentColor: Color,
  isKids: Boolean,
  modifier: Modifier = Modifier,
) {
  val minutes = (watchedMs / 60_000L).toInt()
  val seconds = ((watchedMs % 60_000L) / 1000L).toInt()

  Card(
    modifier = modifier,
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier =
            Modifier.size(34.dp)
              .clip(CircleShape)
              .background(accentColor.copy(alpha = 0.15f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector =
              if (isKids) Icons.Filled.ChildCare else Icons.Filled.PlayCircleFilled,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(20.dp),
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
      }

      Text(
        text = if (minutes > 0) "$minutes phút" else "${seconds}s",
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold,
      )

      val statusNote =
        when {
          !isMonitored -> "Không tính giới hạn"
          isInstalled -> "Đang giám sát"
          else -> "Đang giám sát (chưa cài)"
        }
      Text(
        text = statusNote,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun EyeBreakStatusCard(uiState: GuardUiState) {
  val watchedContMin = (uiState.eyeBreakState.continuousWatchedMs / 60_000L).toInt()
  val targetMin = uiState.config.eyeBreakIntervalMinutes.coerceAtLeast(1)
  val progress =
    (uiState.eyeBreakState.continuousWatchedMs.toFloat() / (targetMin * 60_000f)).coerceIn(0f, 1f)

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.RemoveRedEye,
            contentDescription = null,
            tint = SafeEmerald,
          )
          Text(
            text = "Nhắc nghỉ mắt định kỳ (20-20-20)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
        }
        Text(
          text = "$watchedContMin / $targetMin phút",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = SafeEmerald,
        )
      }

      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
        color = SafeEmerald,
      )

      Text(
        text =
          "Tự động nhắc nghỉ ${uiState.config.eyeBreakDurationSeconds / 60} phút sau mỗi $targetMin phút xem YouTube liên tục.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ActiveRemoteLockAlertCard(message: String) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = DangerCoral.copy(alpha = 0.14f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Lock,
        contentDescription = null,
        tint = DangerCoral,
        modifier = Modifier.size(28.dp),
      )
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Cha mẹ đang khóa YouTube từ xa",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.ExtraBold,
          color = DangerCoral,
        )
        Text(
          text =
            if (message.isNotBlank()) "Lời nhắn: “$message”"
            else "YouTube & YouTube Kids đang bị khóa cho đến khi cha mẹ mở khóa lại.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun ChildPairingCodeCard(
  pairCode: String,
  lastSyncMs: Long,
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  var copied by remember { mutableStateOf(false) }
  val formattedCode =
    com.antigravity.youtubetimeguard.remote.PairingCodeGenerator.formatSpaced(pairCode)
  val isSynced = lastSyncMs > 0L

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Mã ghép nối Máy Cha Mẹ",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Surface(
          color = (if (isSynced) SafeEmerald else WarningAmber).copy(alpha = 0.14f),
          shape = RoundedCornerShape(50),
        ) {
          Text(
            text = if (isSynced) "Đã đồng bộ đám mây" else "Đang kết nối...",
            color = if (isSynced) SafeEmerald else WarningAmber,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(
            text = formattedCode,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 3.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
          )
        }

        FilledTonalButton(
          onClick = {
            val cm =
              context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("PairCode", pairCode))
            copied = true
          },
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(if (copied) "Đã sao chép!" else "Sao chép mã")
        }
      }

      Text(
        text =
          "Trên điện thoại của cha mẹ, chọn chế độ Máy Cha Mẹ rồi nhập mã $formattedCode kèm Mã PIN 4 số để xem giờ và khóa YouTube từ xa.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun QuickActionsCard(
  config: GuardConfig,
  onOpenPinBonus: () -> Unit,
  onOpenMathChallenge: () -> Unit,
  onPreviewLimitOverlay: () -> Unit,
  onPreviewEyeBreakOverlay: () -> Unit,
  onPreviewRemoteLockOverlay: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = "Thao tác nhanh & Kiểm tra màn hình chặn",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        FilledTonalButton(
          onClick = onOpenPinBonus,
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.AddAlarm,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Cấp thêm giờ", fontSize = 13.sp)
        }

        if (config.canUseMathBonusToday) {
          FilledTonalButton(
            onClick = onOpenMathChallenge,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Calculate,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Giải toán +${config.mathBonusMinutes}p", fontSize = 13.sp)
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedButton(
          onClick = onPreviewLimitOverlay,
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.Security,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Thử khóa hết giờ", fontSize = 12.sp)
        }

        OutlinedButton(
          onClick = onPreviewEyeBreakOverlay,
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.NotificationsActive,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Thử nhắc nghỉ mắt", fontSize = 12.sp)
        }
      }

      OutlinedButton(
        onClick = onPreviewRemoteLockOverlay,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Xem thử màn hình Khóa từ xa của Cha mẹ", fontSize = 12.sp)
      }
    }
  }
}

@Composable
private fun ParentBonusBottomSheet(
  onVerifyAndGrant: (pin: String, extraMinutes: Int) -> PinVerifyResult,
) {
  var selectedMinutes by remember { mutableIntStateOf(15) }
  var pinInput by remember { mutableStateOf("") }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Icon(
      imageVector = Icons.Filled.Lock,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(32.dp),
    )
    Text(
      text = "Phụ huynh cấp thêm thời gian xem",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf(15, 30, 60).forEach { mins ->
        FilterChip(
          selected = selectedMinutes == mins,
          onClick = { selectedMinutes = mins },
          label = { Text("+$mins phút") },
        )
      }
    }

    PinDotsIndicator(enteredLength = pinInput.length, isError = errorMsg != null)

    Text(
      text = errorMsg ?: "Nhập mã PIN 4 số để cộng thêm $selectedMinutes phút cho hôm nay",
      style = MaterialTheme.typography.bodySmall,
      color =
        if (errorMsg != null) MaterialTheme.colorScheme.error
        else MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    NumericKeypad(
      onDigitClick = { digit ->
        if (pinInput.length < 4) {
          errorMsg = null
          val next = pinInput + digit
          pinInput = next
          if (next.length == 4) {
            when (val res = onVerifyAndGrant(next, selectedMinutes)) {
              is PinVerifyResult.Success -> pinInput = ""
              is PinVerifyResult.InvalidPin -> {
                pinInput = ""
                errorMsg = "Sai mã PIN (còn ${res.remainingAttempts} lần thử)"
              }
              is PinVerifyResult.LockedOut -> {
                pinInput = ""
                errorMsg = "Tạm khóa nhập PIN trong ${res.remainingSeconds} giây"
              }
            }
          }
        }
      },
      onBackspaceClick = {
        if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
      },
    )
    Spacer(modifier = Modifier.height(16.dp))
  }
}

@Composable
private fun MathChallengeBottomSheet(
  config: GuardConfig,
  onSolvedAll: () -> Boolean,
) {
  val required = config.mathDifficulty.requiredStreak
  var solved by remember { mutableIntStateOf(0) }
  var problem by remember(config.mathDifficulty, solved) {
    mutableStateOf(MathChallengeGenerator.generate(config.mathDifficulty))
  }
  var answer by remember { mutableStateOf("") }
  var feedback by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Giải toán nhận +${config.mathBonusMinutes} phút (${solved + 1}/$required)",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = "Cấp độ: ${config.mathDifficulty.labelVi} • Trả lời đúng $required câu liên tiếp",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Surface(
      color = MaterialTheme.colorScheme.primaryContainer,
      shape = RoundedCornerShape(18.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = problem.expression,
          fontSize = 26.sp,
          fontWeight = FontWeight.ExtraBold,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = if (answer.isEmpty()) "Đáp án của bé: ..." else "Đáp án của bé: $answer",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    if (feedback != null) {
      Text(
        text = feedback!!,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
      )
    }

    NumericKeypad(
      confirmLabel = true,
      onDigitClick = { digit ->
        if (answer.length < 5) {
          feedback = null
          answer += digit
        }
      },
      onBackspaceClick = {
        if (answer.isNotEmpty()) answer = answer.dropLast(1)
      },
      onConfirmClick = {
        if (problem.checkAnswer(answer)) {
          val next = solved + 1
          answer = ""
          feedback = null
          if (next >= required) {
            onSolvedAll()
          } else {
            solved = next
          }
        } else {
          solved = 0
          answer = ""
          problem = MathChallengeGenerator.generate(config.mathDifficulty)
          feedback = "Chưa đúng rồi! Hãy tính lại từ câu 1 nhé."
        }
      },
    )
    Spacer(modifier = Modifier.height(16.dp))
  }
}

fun formatDurationShortVi(durationMs: Long): String {
  val totalMinutes = ((durationMs + 59_999L) / 60_000L).toInt().coerceAtLeast(0)
  val hours = totalMinutes / 60
  val mins = totalMinutes % 60
  return if (hours > 0) "${hours}g ${mins}p" else "$mins phút"
}

@Preview(showBackground = true)
@Composable
fun DashboardScreenPreview() {
  YouTubeTimeGuardTheme {
    DashboardScreen(
      uiState =
        GuardUiState(
          config = GuardConfig(isPinSet = true, dailyLimitMinutes = 60, bonusMinutesToday = 15),
          todaySummary =
            TodayUsageSummary(
              youtubeMs = 24 * 60_000L,
              youtubeKidsMs = 12 * 60_000L,
              activeTrackedMs = 36 * 60_000L,
              effectiveLimitMs = 75 * 60_000L,
              hasUsagePermission = true,
            ),
          permissions =
            PermissionStatus(
              hasUsageAccess = true,
              hasOverlayPermission = true,
              hasNotificationPermission = true,
            ),
          isServiceRunning = true,
          isYouTubeInstalled = true,
          isYouTubeKidsInstalled = true,
        ),
      onRequestUsagePermission = {},
      onRequestOverlayPermission = {},
      onRequestNotificationPermission = {},
      onGrantBonusWithPin = { _, _ -> PinVerifyResult.Success },
      onClaimMathBonus = { true },
      onPreviewOverlay = {},
    )
  }
}
