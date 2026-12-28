package com.antigravity.youtubetimeguard.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antigravity.youtubetimeguard.data.GuardConfig
import com.antigravity.youtubetimeguard.data.PinVerifyResult
import com.antigravity.youtubetimeguard.domain.MathDifficulty
import com.antigravity.youtubetimeguard.ui.components.NumericKeypad
import com.antigravity.youtubetimeguard.ui.components.PinDotsIndicator
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ParentSettingsScreen(
  config: GuardConfig,
  isUnlocked: Boolean,
  onUnlockWithPin: (String) -> PinVerifyResult,
  onLockNow: () -> Unit,
  onToggleMonitoring: (Boolean) -> Unit,
  onUpdateDailyLimit: (Int) -> Unit,
  onUpdateEarlyWarning: (Int) -> Unit,
  onUpdateMonitoredApps: (youtube: Boolean, youtubeKids: Boolean) -> Unit,
  onUpdateEyeBreak: (enabled: Boolean, intervalMinutes: Int, durationSeconds: Int) -> Unit,
  onUpdateMathBonus:
    (allow: Boolean, bonusMinutes: Int, maxPerDay: Int, difficulty: MathDifficulty) -> Unit,
  onChangePin: (String) -> Boolean,
  onResetTodayBonus: () -> Unit,
  onSwitchToParentRemoteMode: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  if (!isUnlocked) {
    ParentPinGateView(
      onVerifyPin = onUnlockWithPin,
      modifier = modifier,
    )
    return
  }

  var showChangePinSheet by remember { mutableStateOf(false) }
  var statusToastText by remember { mutableStateOf<String?>(null) }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Header with Instant Lock Button
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Cài đặt Phụ huynh",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.ExtraBold,
        )
        Text(
          text = statusToastText ?: "Tự động khóa lại khi rời khỏi mục này",
          style = MaterialTheme.typography.bodySmall,
          color =
            if (statusToastText != null) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      FilledTonalButton(
        onClick = onLockNow,
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Khóa ngay")
      }
    }

    // 1. Monitoring Master Switch & Monitored Apps
    Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "Bảo vệ & Ứng dụng kiểm soát",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )

        SettingSwitchRow(
          title = "Bật giám sát & chặn khi hết giờ",
          subtitle = "Chạy nền tự động và tự khởi động lại cùng điện thoại",
          checked = config.isMonitoringEnabled,
          onCheckedChange = onToggleMonitoring,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        SettingSwitchRow(
          title = "Quản lý ứng dụng YouTube",
          subtitle = "Gói: com.google.android.youtube",
          checked = config.monitorYouTube,
          onCheckedChange = { checked ->
            onUpdateMonitoredApps(checked, config.monitorYouTubeKids)
          },
        )

        SettingSwitchRow(
          title = "Quản lý ứng dụng YouTube Kids",
          subtitle = "Gói: com.google.android.apps.youtube.kids",
          checked = config.monitorYouTubeKids,
          onCheckedChange = { checked ->
            onUpdateMonitoredApps(config.monitorYouTube, checked)
          },
        )
      }
    }

    // 2. Daily Watch Limit & Early Warning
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
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Giới hạn giờ xem mỗi ngày",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${config.dailyLimitMinutes} phút",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.ExtraBold,
          )
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(30, 45, 60, 90, 120, 180).forEach { preset ->
            FilterChip(
              selected = config.dailyLimitMinutes == preset,
              onClick = { onUpdateDailyLimit(preset) },
              label = { Text("${preset}p") },
            )
          }
        }

        Slider(
          value = config.dailyLimitMinutes.toFloat(),
          onValueChange = { raw ->
            val stepped = ((raw / 5f).roundToInt() * 5).coerceIn(15, 240)
            if (stepped != config.dailyLimitMinutes) {
              onUpdateDailyLimit(stepped)
            }
          },
          valueRange = 15f..240f,
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        Text(
          text = "Thông báo cảnh báo sớm trước khi khóa",
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(5, 10, 15).forEach { warnMin ->
            FilterChip(
              selected = config.earlyWarningMinutes == warnMin,
              onClick = { onUpdateEarlyWarning(warnMin) },
              label = { Text("Trước $warnMin phút") },
            )
          }
        }
      }
    }

    // 3. Periodic Eye-Break 20-20-20 Settings
    Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SettingSwitchRow(
          title = "Nhắc nghỉ mắt định kỳ (20-20-20)",
          subtitle = "Tạm dừng YouTube đếm ngược để bé thư giãn mắt",
          checked = config.eyeBreakEnabled,
          onCheckedChange = { enabled ->
            onUpdateEyeBreak(
              enabled,
              config.eyeBreakIntervalMinutes,
              config.eyeBreakDurationSeconds,
            )
          },
        )

        if (config.eyeBreakEnabled) {
          Text(
            text = "Nhắc sau mỗi khoảng thời gian xem liên tục:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 20, 30, 45).forEach { mins ->
              FilterChip(
                selected = config.eyeBreakIntervalMinutes == mins,
                onClick = {
                  onUpdateEyeBreak(true, mins, config.eyeBreakDurationSeconds)
                },
                label = { Text("$mins phút") },
              )
            }
          }

          Text(
            text = "Thời gian đếm ngược nghỉ mắt:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(60 to "1 phút", 120 to "2 phút", 180 to "3 phút").forEach { (sec, label) ->
              FilterChip(
                selected = config.eyeBreakDurationSeconds == sec,
                onClick = {
                  onUpdateEyeBreak(true, config.eyeBreakIntervalMinutes, sec)
                },
                label = { Text(label) },
              )
            }
          }
        }
      }
    }

    // 4. Bonus Time via Math Challenge Settings
    Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(20.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SettingSwitchRow(
          title = "Cho phép giải toán xin thêm giờ",
          subtitle = "Trẻ giải đúng 3 phép tính liên tiếp để nhận thêm phút thưởng",
          checked = config.allowMathBonus,
          onCheckedChange = { allow ->
            onUpdateMathBonus(
              allow,
              config.mathBonusMinutes,
              config.maxMathBonusPerDay,
              config.mathDifficulty,
            )
          },
        )

        if (config.allowMathBonus) {
          Text(
            text = "Số phút thưởng mỗi lần giải đố thành công:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(10, 15, 20).forEach { mins ->
              FilterChip(
                selected = config.mathBonusMinutes == mins,
                onClick = {
                  onUpdateMathBonus(
                    true,
                    mins,
                    config.maxMathBonusPerDay,
                    config.mathDifficulty,
                  )
                },
                label = { Text("+$mins phút") },
              )
            }
          }

          Text(
            text = "Số lần tối đa mỗi ngày:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 2).forEach { count ->
              FilterChip(
                selected = config.maxMathBonusPerDay == count,
                onClick = {
                  onUpdateMathBonus(
                    true,
                    config.mathBonusMinutes,
                    count,
                    config.mathDifficulty,
                  )
                },
                label = { Text("$count lần/ngày") },
              )
            }
          }

          Text(
            text = "Độ khó bài toán:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MathDifficulty.entries.forEach { diff ->
              FilterChip(
                selected = config.mathDifficulty == diff,
                onClick = {
                  onUpdateMathBonus(
                    true,
                    config.mathBonusMinutes,
                    config.maxMathBonusPerDay,
                    diff,
                  )
                },
                label = { Text(diff.labelVi) },
              )
            }
          }
        }
      }
    }

    // 5. Security & Reset Bonus Card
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
          text = "Bảo mật & Quản lý thưởng hôm nay",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = { showChangePinSheet = true },
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Password,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Đổi mã PIN")
          }

          OutlinedButton(
            onClick = {
              onResetTodayBonus()
              statusToastText = "Đã đặt lại phút thưởng hôm nay về 0"
            },
            enabled = config.bonusMinutesToday > 0,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.RestartAlt,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Xóa +${config.bonusMinutesToday}p thưởng")
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        OutlinedButton(
          onClick = onSwitchToParentRemoteMode,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text("Chuyển máy này sang chế độ Máy Cha Mẹ (Khóa từ xa)")
        }
      }
    }
  }

  if (showChangePinSheet) {
    ModalBottomSheet(onDismissRequest = { showChangePinSheet = false }) {
      ChangePinBottomSheet(
        onSaveNewPin = { newPin ->
          val ok = onChangePin(newPin)
          if (ok) {
            showChangePinSheet = false
            statusToastText = "Đã cập nhật mã PIN Phụ huynh mới!"
          }
        }
      )
    }
  }
}

@Composable
private fun ParentPinGateView(
  onVerifyPin: (String) -> PinVerifyResult,
  modifier: Modifier = Modifier,
) {
  var pinInput by remember { mutableStateOf("") }
  var errorText by remember { mutableStateOf<String?>(null) }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Box(
      modifier =
        Modifier.size(72.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.LockOpen,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(36.dp),
      )
    }

    Text(
      text = "Khu vực dành cho Phụ huynh",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )

    Text(
      text = "Nhập mã PIN 4 chữ số để thay đổi giới hạn giờ xem, cấu hình nghỉ mắt hoặc tắt/bật giám sát.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        PinDotsIndicator(
          enteredLength = pinInput.length,
          isError = errorText != null,
        )

        if (errorText != null) {
          Text(
            text = errorText!!,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
          )
        }

        NumericKeypad(
          onDigitClick = { digit ->
            if (pinInput.length < 4) {
              errorText = null
              val next = pinInput + digit
              pinInput = next
              if (next.length == 4) {
                when (val res = onVerifyPin(next)) {
                  is PinVerifyResult.Success -> pinInput = ""
                  is PinVerifyResult.InvalidPin -> {
                    pinInput = ""
                    errorText = "Mã PIN không chính xác (còn ${res.remainingAttempts} lần thử)"
                  }
                  is PinVerifyResult.LockedOut -> {
                    pinInput = ""
                    errorText = "Nhập sai quá nhiều lần. Thử lại sau ${res.remainingSeconds} giây."
                  }
                }
              }
            }
          },
          onBackspaceClick = {
            if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
          },
        )
      }
    }
  }
}

@Composable
private fun SettingSwitchRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
    )
  }
}

@Composable
private fun ChangePinBottomSheet(
  onSaveNewPin: (String) -> Unit,
) {
  var firstPin by remember { mutableStateOf("") }
  var secondPin by remember { mutableStateOf("") }
  var isConfirmStep by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text(
      text = if (!isConfirmStep) "Nhập mã PIN mới (4 số)" else "Xác nhận lại mã PIN mới",
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
    )

    PinDotsIndicator(
      enteredLength = if (!isConfirmStep) firstPin.length else secondPin.length,
      isError = errorText != null,
    )

    if (errorText != null) {
      Text(
        text = errorText!!,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodySmall,
      )
    }

    NumericKeypad(
      onDigitClick = { digit ->
        errorText = null
        if (!isConfirmStep) {
          if (firstPin.length < 4) {
            val next = firstPin + digit
            firstPin = next
            if (next.length == 4) {
              isConfirmStep = true
            }
          }
        } else {
          if (secondPin.length < 4) {
            val next = secondPin + digit
            secondPin = next
            if (next.length == 4) {
              if (next == firstPin) {
                onSaveNewPin(next)
              } else {
                firstPin = ""
                secondPin = ""
                isConfirmStep = false
                errorText = "Mã PIN xác nhận không khớp. Hãy nhập lại mã mới."
              }
            }
          }
        }
      },
      onBackspaceClick = {
        if (!isConfirmStep) {
          if (firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1)
        } else {
          if (secondPin.isNotEmpty()) secondPin = secondPin.dropLast(1)
        }
      },
    )
    Spacer(modifier = Modifier.height(16.dp))
  }
}
