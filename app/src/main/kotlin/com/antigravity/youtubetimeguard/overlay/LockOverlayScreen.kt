package com.antigravity.youtubetimeguard.overlay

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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.youtubetimeguard.data.GuardConfig
import com.antigravity.youtubetimeguard.data.PinVerifyResult
import com.antigravity.youtubetimeguard.domain.MathChallengeGenerator
import com.antigravity.youtubetimeguard.ui.components.NumericKeypad
import com.antigravity.youtubetimeguard.ui.components.PinDotsIndicator

enum class OverlayMode {
  DAILY_LIMIT_REACHED,
  EYE_BREAK,
  REMOTE_LOCKED,
}

data class OverlayDisplayState(
  val mode: OverlayMode = OverlayMode.DAILY_LIMIT_REACHED,
  val watchedMinutes: Int = 60,
  val limitMinutes: Int = 60,
  val youtubeMinutes: Int = 45,
  val youtubeKidsMinutes: Int = 15,
  val eyeBreakRemainingSeconds: Int = 120,
  val remoteLockMessage: String = "",
  val isPreviewMode: Boolean = false,
)

private enum class UnlockPanel {
  NONE,
  PARENT_PIN,
  MATH_CHALLENGE,
}

@Composable
fun LockOverlayScreen(
  state: OverlayDisplayState,
  config: GuardConfig,
  onExitHome: () -> Unit,
  onVerifyPinAndGrantBonus: (pin: String, bonusMinutes: Int) -> PinVerifyResult,
  onVerifyPinAndSkipEyeBreak: (pin: String) -> PinVerifyResult,
  onVerifyPinAndUnlockRemote: (pin: String) -> PinVerifyResult = { PinVerifyResult.Success },
  onCompleteMathBonus: () -> Boolean,
) {
  val gradientColors =
    when (state.mode) {
      OverlayMode.DAILY_LIMIT_REACHED ->
        listOf(
          Color(0xFF1A1025),
          Color(0xFF2D142C),
          Color(0xFF12131A),
        )
      OverlayMode.EYE_BREAK ->
        listOf(
          Color(0xFF0A2426),
          Color(0xFF0F3832),
          Color(0xFF0D1B22),
        )
      OverlayMode.REMOTE_LOCKED ->
        listOf(
          Color(0xFF12183B),
          Color(0xFF2B1438),
          Color(0xFF101324),
        )
    }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(Brush.verticalGradient(gradientColors))
        .safeDrawingPadding()
        .padding(horizontal = 20.dp, vertical = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    when (state.mode) {
      OverlayMode.DAILY_LIMIT_REACHED ->
        DailyLimitLockContent(
          state = state,
          config = config,
          onExitHome = onExitHome,
          onVerifyPinAndGrantBonus = onVerifyPinAndGrantBonus,
          onCompleteMathBonus = onCompleteMathBonus,
        )
      OverlayMode.EYE_BREAK ->
        EyeBreakLockContent(
          state = state,
          onExitHome = onExitHome,
          onVerifyPinAndSkipEyeBreak = onVerifyPinAndSkipEyeBreak,
        )
      OverlayMode.REMOTE_LOCKED ->
        RemoteLockContent(
          state = state,
          onExitHome = onExitHome,
          onVerifyPinAndUnlockRemote = onVerifyPinAndUnlockRemote,
        )
    }
  }
}

@Composable
private fun RemoteLockContent(
  state: OverlayDisplayState,
  onExitHome: () -> Unit,
  onVerifyPinAndUnlockRemote: (pin: String) -> PinVerifyResult,
) {
  var showPinPanel by remember { mutableStateOf(false) }
  var pinInput by remember { mutableStateOf("") }
  var pinError by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    if (state.isPreviewMode) {
      Surface(
        color = Color(0xFF90CAF9).copy(alpha = 0.22f),
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = "CHẾ ĐỘ XEM THỬ KHÓA TỪ XA",
          color = Color(0xFFBBDEFB),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
      }
    }

    Box(
      modifier =
        Modifier.size(84.dp)
          .clip(CircleShape)
          .background(Color(0xFFFF5252).copy(alpha = 0.20f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.Security,
        contentDescription = null,
        tint = Color(0xFFFF8A80),
        modifier = Modifier.size(44.dp),
      )
    }

    Text(
      text = "Cha mẹ đã khóa YouTube từ xa!",
      color = Color.White,
      fontSize = 24.sp,
      fontWeight = FontWeight.ExtraBold,
      textAlign = TextAlign.Center,
    )

    if (state.remoteLockMessage.isNotBlank()) {
      Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "LỜI NHẮN TỪ CHA MẸ",
            color = Color(0xFFFFD54F),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "“${state.remoteLockMessage}”",
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 26.sp,
          )
        }
      }
    } else {
      Text(
        text =
          "YouTube và YouTube Kids đang tạm khóa theo yêu cầu từ điện thoại của cha mẹ. " +
            "Hôm nay đã xem ${state.watchedMinutes}/${state.limitMinutes} phút.",
        color = Color(0xFFD0D4DC),
        fontSize = 14.sp,
        textAlign = TextAlign.Center,
        lineHeight = 20.sp,
      )
    }

    Button(
      onClick = onExitHome,
      modifier = Modifier.fillMaxWidth().height(54.dp),
      shape = RoundedCornerShape(16.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = Color(0xFFE53935),
          contentColor = Color.White,
        ),
    ) {
      Icon(imageVector = Icons.Filled.Home, contentDescription = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (state.isPreviewMode) "Đóng màn hình xem thử" else "Về màn hình chính",
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
      )
    }

    TextButton(onClick = { showPinPanel = !showPinPanel }) {
      Icon(
        imageVector = Icons.Filled.Lock,
        contentDescription = null,
        tint = Color(0xFFB3C5FF),
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text(
        text =
          if (showPinPanel) "Ẩn khung nhập mã PIN"
          else "Cha mẹ mở khóa trực tiếp bằng mã PIN",
        color = Color(0xFFB3C5FF),
      )
    }

    if (showPinPanel) {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Nhập mã PIN Phụ huynh để tắt khóa từ xa",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
          )
          PinDotsIndicator(enteredLength = pinInput.length, isError = pinError != null)
          if (pinError != null) {
            Text(
              text = pinError!!,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
              textAlign = TextAlign.Center,
            )
          }
          NumericKeypad(
            onDigitClick = { digit ->
              if (pinInput.length < 4) {
                pinError = null
                val next = pinInput + digit
                pinInput = next
                if (next.length == 4) {
                  when (val res = onVerifyPinAndUnlockRemote(next)) {
                    is PinVerifyResult.Success -> {
                      pinInput = ""
                      showPinPanel = false
                    }
                    is PinVerifyResult.InvalidPin -> {
                      pinInput = ""
                      pinError = "Mã PIN không đúng (còn ${res.remainingAttempts} lần thử)"
                    }
                    is PinVerifyResult.LockedOut -> {
                      pinInput = ""
                      pinError = "Tạm khóa nhập PIN trong ${res.remainingSeconds} giây"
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
}

@Composable
private fun DailyLimitLockContent(
  state: OverlayDisplayState,
  config: GuardConfig,
  onExitHome: () -> Unit,
  onVerifyPinAndGrantBonus: (pin: String, bonusMinutes: Int) -> PinVerifyResult,
  onCompleteMathBonus: () -> Boolean,
) {
  var activePanel by remember { mutableStateOf(UnlockPanel.NONE) }
  var selectedBonusMinutes by remember { mutableIntStateOf(15) }
  var pinInput by remember { mutableStateOf("") }
  var pinErrorText by remember { mutableStateOf<String?>(null) }

  val requiredStreak = config.mathDifficulty.requiredStreak
  var solvedCount by remember { mutableIntStateOf(0) }
  var currentProblem by remember(config.mathDifficulty, solvedCount) {
    mutableStateOf(MathChallengeGenerator.generate(config.mathDifficulty))
  }
  var mathAnswerInput by remember { mutableStateOf("") }
  var mathFeedback by remember { mutableStateOf<String?>(null) }

  Column(
    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    if (state.isPreviewMode) {
      Surface(
        color = Color(0xFFFFB74D).copy(alpha = 0.2f),
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = "CHẾ ĐỘ XEM THỬ MÀN HÌNH CHẶN",
          color = Color(0xFFFFD54F),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
      }
    }

    Box(
      modifier =
        Modifier.size(76.dp)
          .clip(CircleShape)
          .background(Color(0xFFFF5252).copy(alpha = 0.18f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.HourglassEmpty,
        contentDescription = null,
        tint = Color(0xFFFF6E6E),
        modifier = Modifier.size(40.dp),
      )
    }

    Text(
      text = "Đã hết giờ xem YouTube hôm nay!",
      color = Color.White,
      fontSize = 23.sp,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )

    Text(
      text =
        "Hôm nay đã xem ${state.watchedMinutes}/${state.limitMinutes} phút " +
          "(YouTube: ${state.youtubeMinutes}p • YT Kids: ${state.youtubeKidsMinutes}p). " +
          "Hãy nghỉ ngơi, đọc sách hoặc vận động nhé!",
      color = Color(0xFFD0D4DC),
      fontSize = 14.sp,
      textAlign = TextAlign.Center,
      lineHeight = 20.sp,
    )

    Button(
      onClick = onExitHome,
      modifier = Modifier.fillMaxWidth().height(52.dp),
      shape = RoundedCornerShape(16.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = Color(0xFFFF5252),
          contentColor = Color.White,
        ),
    ) {
      Icon(imageVector = Icons.Filled.Home, contentDescription = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (state.isPreviewMode) "Đóng màn hình xem thử" else "Về màn hình chính",
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(
        onClick = {
          activePanel =
            if (activePanel == UnlockPanel.PARENT_PIN) UnlockPanel.NONE else UnlockPanel.PARENT_PIN
          pinInput = ""
          pinErrorText = null
        },
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("Mã PIN Phụ huynh", fontSize = 13.sp)
      }

      if (config.canUseMathBonusToday) {
        OutlinedButton(
          onClick = {
            activePanel =
              if (activePanel == UnlockPanel.MATH_CHALLENGE) UnlockPanel.NONE
              else UnlockPanel.MATH_CHALLENGE
            mathAnswerInput = ""
            mathFeedback = null
          },
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF80CBC4)),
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

    if (activePanel == UnlockPanel.PARENT_PIN) {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Phụ huynh cấp thêm giờ",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(15, 30, 60).forEach { mins ->
              FilterChip(
                selected = selectedBonusMinutes == mins,
                onClick = { selectedBonusMinutes = mins },
                label = { Text("+$mins phút") },
              )
            }
          }

          PinDotsIndicator(
            enteredLength = pinInput.length,
            isError = pinErrorText != null,
          )

          if (pinErrorText != null) {
            Text(
              text = pinErrorText!!,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
              textAlign = TextAlign.Center,
            )
          } else {
            Text(
              text = "Nhập mã PIN 4 số để cộng thêm $selectedBonusMinutes phút hôm nay",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          NumericKeypad(
            onDigitClick = { digit ->
              if (pinInput.length < 4) {
                pinErrorText = null
                val next = pinInput + digit
                pinInput = next
                if (next.length == 4) {
                  when (val res = onVerifyPinAndGrantBonus(next, selectedBonusMinutes)) {
                    is PinVerifyResult.Success -> {
                      pinInput = ""
                      activePanel = UnlockPanel.NONE
                    }
                    is PinVerifyResult.InvalidPin -> {
                      pinInput = ""
                      pinErrorText = "Mã PIN không đúng (còn ${res.remainingAttempts} lần thử)"
                    }
                    is PinVerifyResult.LockedOut -> {
                      pinInput = ""
                      pinErrorText = "Tạm khóa nhập PIN trong ${res.remainingSeconds} giây"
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

    if (activePanel == UnlockPanel.MATH_CHALLENGE && config.canUseMathBonusToday) {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "Thử thách Toán học (${solvedCount + 1}/$requiredStreak)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Giải đúng $requiredStreak câu liên tiếp để nhận thêm ${config.mathBonusMinutes} phút xem!",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )

          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(
                text = currentProblem.expression,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = if (mathAnswerInput.isEmpty()) "Đáp án: ..." else "Đáp án: $mathAnswerInput",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }

          if (mathFeedback != null) {
            Text(
              text = mathFeedback!!,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
            )
          }

          NumericKeypad(
            confirmLabel = true,
            onDigitClick = { digit ->
              if (mathAnswerInput.length < 5) {
                mathFeedback = null
                mathAnswerInput += digit
              }
            },
            onBackspaceClick = {
              if (mathAnswerInput.isNotEmpty()) mathAnswerInput = mathAnswerInput.dropLast(1)
            },
            onConfirmClick = {
              if (currentProblem.checkAnswer(mathAnswerInput)) {
                val nextSolved = solvedCount + 1
                mathAnswerInput = ""
                mathFeedback = null
                if (nextSolved >= requiredStreak) {
                  onCompleteMathBonus()
                  solvedCount = 0
                  activePanel = UnlockPanel.NONE
                } else {
                  solvedCount = nextSolved
                }
              } else {
                solvedCount = 0
                mathAnswerInput = ""
                currentProblem = MathChallengeGenerator.generate(config.mathDifficulty)
                mathFeedback = "Chưa chính xác! Chuỗi câu trở về 0, hãy tính cẩn thận nhé."
              }
            },
          )
        }
      }
    }
  }
}

@Composable
private fun EyeBreakLockContent(
  state: OverlayDisplayState,
  onExitHome: () -> Unit,
  onVerifyPinAndSkipEyeBreak: (pin: String) -> PinVerifyResult,
) {
  var showPinOverride by remember { mutableStateOf(false) }
  var pinInput by remember { mutableStateOf("") }
  var pinError by remember { mutableStateOf<String?>(null) }

  val mins = state.eyeBreakRemainingSeconds / 60
  val secs = state.eyeBreakRemainingSeconds % 60
  val formattedCountdown = "%02d:%02d".format(mins, secs)

  Column(
    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    if (state.isPreviewMode) {
      Surface(
        color = Color(0xFF4DB6AC).copy(alpha = 0.25f),
        shape = RoundedCornerShape(50),
      ) {
        Text(
          text = "CHẾ ĐỘ XEM THỬ NHẮC NGHỈ MẮT",
          color = Color(0xFF80CBC4),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
      }
    }

    Box(
      modifier =
        Modifier.size(80.dp)
          .clip(CircleShape)
          .background(Color(0xFF26A69A).copy(alpha = 0.22f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.RemoveRedEye,
        contentDescription = null,
        tint = Color(0xFF80CBC4),
        modifier = Modifier.size(42.dp),
      )
    }

    Text(
      text = "Nghỉ mắt thư giãn nhé!",
      color = Color.White,
      fontSize = 24.sp,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
    )

    Text(
      text =
        "Quy tắc 20-20-20 bảo vệ mắt: Hãy rời mắt khỏi màn hình, chớp mắt đều và nhìn ra xa ít nhất 6 mét cho đến khi hết giờ đếm ngược.",
      color = Color(0xFFC8E6C9),
      fontSize = 14.sp,
      textAlign = TextAlign.Center,
      lineHeight = 20.sp,
    )

    Surface(
      color = Color.White.copy(alpha = 0.1f),
      shape = RoundedCornerShape(24.dp),
    ) {
      Text(
        text = formattedCountdown,
        color = Color(0xFF80CBC4),
        fontSize = 48.sp,
        fontWeight = FontWeight.ExtraBold,
        modifier = Modifier.padding(horizontal = 36.dp, vertical = 14.dp),
      )
    }

    Button(
      onClick = onExitHome,
      modifier = Modifier.fillMaxWidth().height(52.dp),
      shape = RoundedCornerShape(16.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = Color(0xFF26A69A),
          contentColor = Color.White,
        ),
    ) {
      Icon(imageVector = Icons.Filled.Home, contentDescription = null)
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (state.isPreviewMode) "Đóng màn hình xem thử" else "Về màn hình chính nghỉ ngơi",
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
      )
    }

    TextButton(onClick = { showPinOverride = !showPinOverride }) {
      Text(
        text =
          if (showPinOverride) "Ẩn mở khóa phụ huynh"
          else "Phụ huynh bỏ qua lần nghỉ này (Mã PIN)",
        color = Color(0xFFB2DFDB),
      )
    }

    if (showPinOverride) {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Nhập mã PIN Phụ huynh để bỏ qua",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          PinDotsIndicator(enteredLength = pinInput.length, isError = pinError != null)
          if (pinError != null) {
            Text(
              text = pinError!!,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
            )
          }
          NumericKeypad(
            onDigitClick = { digit ->
              if (pinInput.length < 4) {
                pinError = null
                val next = pinInput + digit
                pinInput = next
                if (next.length == 4) {
                  when (val res = onVerifyPinAndSkipEyeBreak(next)) {
                    is PinVerifyResult.Success -> {
                      pinInput = ""
                      showPinOverride = false
                    }
                    is PinVerifyResult.InvalidPin -> {
                      pinInput = ""
                      pinError = "Sai mã PIN (còn ${res.remainingAttempts} lần)"
                    }
                    is PinVerifyResult.LockedOut -> {
                      pinInput = ""
                      pinError = "Khóa tạm ${res.remainingSeconds} giây"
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
}
