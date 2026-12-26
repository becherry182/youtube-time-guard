package com.antigravity.youtubetimeguard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PinDotsIndicator(
  enteredLength: Int,
  totalLength: Int = 4,
  isError: Boolean = false,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    repeat(totalLength) { index ->
      val filled = index < enteredLength
      val activeColor =
        if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
      Box(
        modifier =
          Modifier.size(18.dp)
            .clip(CircleShape)
            .background(if (filled) activeColor else activeColor.copy(alpha = 0.14f))
            .border(
              width = 1.5.dp,
              color = if (filled) activeColor else activeColor.copy(alpha = 0.45f),
              shape = CircleShape,
            )
      )
    }
  }
}

@Composable
fun NumericKeypad(
  onDigitClick: (String) -> Unit,
  onBackspaceClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  confirmLabel: Boolean = false,
  onConfirmClick: (() -> Unit)? = null,
) {
  val rows =
    listOf(
      listOf("1", "2", "3"),
      listOf("4", "5", "6"),
      listOf("7", "8", "9"),
    )

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    rows.forEach { rowDigits ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        rowDigits.forEach { digit ->
          KeypadButton(
            modifier = Modifier.weight(1f),
            enabled = enabled,
            onClick = { onDigitClick(digit) },
          ) {
            Text(
              text = digit,
              fontSize = 22.sp,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (confirmLabel && onConfirmClick != null) {
        KeypadButton(
          modifier = Modifier.weight(1f),
          enabled = enabled,
          onClick = onBackspaceClick,
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Backspace,
            contentDescription = "Xóa",
          )
        }
        KeypadButton(
          modifier = Modifier.weight(1f),
          enabled = enabled,
          onClick = { onDigitClick("0") },
        ) {
          Text(
            text = "0",
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
        KeypadButton(
          modifier = Modifier.weight(1f),
          enabled = enabled,
          isAccent = true,
          onClick = onConfirmClick,
        ) {
          Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = "Xác nhận",
          )
        }
      } else {
        Box(modifier = Modifier.weight(1f).height(54.dp))
        KeypadButton(
          modifier = Modifier.weight(1f),
          enabled = enabled,
          onClick = { onDigitClick("0") },
        ) {
          Text(
            text = "0",
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
        KeypadButton(
          modifier = Modifier.weight(1f),
          enabled = enabled,
          onClick = onBackspaceClick,
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Backspace,
            contentDescription = "Xóa",
          )
        }
      }
    }
  }
}

@Composable
private fun KeypadButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isAccent: Boolean = false,
  content: @Composable () -> Unit,
) {
  FilledTonalButton(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(16.dp),
    modifier = modifier.height(54.dp).padding(0.dp),
    colors =
      if (isAccent) {
        androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
        )
      } else {
        androidx.compose.material3.ButtonDefaults.filledTonalButtonColors()
      },
  ) {
    content()
  }
}
