package com.antigravity.youtubetimeguard.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.antigravity.youtubetimeguard.ui.components.NumericKeypad
import com.antigravity.youtubetimeguard.ui.components.PinDotsIndicator

private enum class SetupStep {
  CREATE_PIN,
  CONFIRM_PIN,
  CHOOSE_LIMIT,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinSetupScreen(
  onCompleteSetup: (pin: String, dailyLimitMinutes: Int) -> Unit,
  onBackToRoleSelect: () -> Unit = {},
) {
  var step by remember { mutableStateOf(SetupStep.CREATE_PIN) }
  var firstPin by remember { mutableStateOf("") }
  var confirmPin by remember { mutableStateOf("") }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var selectedLimit by remember { mutableIntStateOf(60) }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Spacer(modifier = Modifier.height(8.dp))

    Box(
      modifier =
        Modifier.size(72.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.Security,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(38.dp),
      )
    }

    Text(
      text = "Thiết lập Máy của Con",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )

    when (step) {
      SetupStep.CREATE_PIN -> {
        Text(
          text =
            "Tạo mã PIN 4 chữ số dành riêng cho phụ huynh. Trẻ sẽ không thể tự ý đổi giới hạn giờ xem hoặc tắt bảo vệ nếu không có mã PIN này.",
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
            Text(
              text = "Bước 1/3: Nhập mã PIN mới (4 số)",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            PinDotsIndicator(enteredLength = firstPin.length)
            NumericKeypad(
              onDigitClick = { digit ->
                if (firstPin.length < 4) {
                  val next = firstPin + digit
                  firstPin = next
                  if (next.length == 4) {
                    errorMessage = null
                    step = SetupStep.CONFIRM_PIN
                  }
                }
              },
              onBackspaceClick = {
                if (firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1)
              },
            )
            TextButton(onClick = onBackToRoleSelect) {
              Text("Quay lại chọn vai trò (Máy Cha Mẹ)")
            }
          }
        }
      }

      SetupStep.CONFIRM_PIN -> {
        Text(
          text = "Nhập lại mã PIN 4 chữ số vừa tạo để xác nhận chính xác.",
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Text(
              text = "Bước 2/3: Xác nhận lại mã PIN",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            PinDotsIndicator(
              enteredLength = confirmPin.length,
              isError = errorMessage != null,
            )
            if (errorMessage != null) {
              Text(
                text = errorMessage!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
              )
            }
            NumericKeypad(
              onDigitClick = { digit ->
                if (confirmPin.length < 4) {
                  errorMessage = null
                  val next = confirmPin + digit
                  confirmPin = next
                  if (next.length == 4) {
                    if (next == firstPin) {
                      step = SetupStep.CHOOSE_LIMIT
                    } else {
                      confirmPin = ""
                      errorMessage = "Mã PIN xác nhận chưa khớp. Vui lòng thử lại!"
                    }
                  }
                }
              },
              onBackspaceClick = {
                if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1)
              },
            )
            TextButton(
              onClick = {
                firstPin = ""
                confirmPin = ""
                errorMessage = null
                step = SetupStep.CREATE_PIN
              }
            ) {
              Text("Quay lại tạo mã PIN khác")
            }
          }
        }
      }

      SetupStep.CHOOSE_LIMIT -> {
        Text(
          text = "Chọn tổng thời gian tối đa trẻ được xem YouTube & YouTube Kids mỗi ngày.",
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Text(
              text = "Bước 3/3: Giới hạn giờ xem mỗi ngày",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )

            Text(
              text = "$selectedLimit phút / ngày",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.ExtraBold,
            )

            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(30, 45, 60, 90, 120).forEach { mins ->
                FilterChip(
                  selected = selectedLimit == mins,
                  onClick = { selectedLimit = mins },
                  label = { Text("$mins phút") },
                )
              }
            }

            Text(
              text =
                "• Tự động nhắc sớm 5 phút trước khi hết giờ\n" +
                  "• Nhắc nghỉ mắt 20-20-20 sau mỗi 30 phút xem liên tục\n" +
                  "• Quản lý đồng thời cả YouTube và YouTube Kids",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.fillMaxWidth(),
            )

            Button(
              onClick = { onCompleteSetup(firstPin, selectedLimit) },
              modifier = Modifier.fillMaxWidth().height(52.dp),
              shape = RoundedCornerShape(16.dp),
            ) {
              Text(
                text = "Hoàn tất & Bắt đầu Bảo vệ",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
            }
          }
        }
      }
    }
  }
}
