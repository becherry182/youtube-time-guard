package com.antigravity.youtubetimeguard.ui.remote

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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.youtubetimeguard.remote.PairingCodeGenerator
import com.antigravity.youtubetimeguard.remote.RemoteChildStatus
import com.antigravity.youtubetimeguard.ui.theme.DangerCoral
import com.antigravity.youtubetimeguard.ui.theme.SafeEmerald
import com.antigravity.youtubetimeguard.ui.theme.WarningAmber
import com.antigravity.youtubetimeguard.ui.theme.YouTubeKidsOrange
import com.antigravity.youtubetimeguard.ui.theme.YouTubeRed
import kotlinx.coroutines.delay

data class RemoteParentUiState(
  val linkedPairCode: String = "",
  val isLinked: Boolean = false,
  val isLoading: Boolean = false,
  val isSendingCommand: Boolean = false,
  val status: RemoteChildStatus? = null,
  val errorMessage: String? = null,
  val actionFeedback: String? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemoteParentScreen(
  state: RemoteParentUiState,
  onConnect: (pairCode: String, pin: String) -> Unit,
  onRefresh: () -> Unit,
  onSendLock: (locked: Boolean, message: String) -> Unit,
  onDisconnect: () -> Unit,
  onSwitchToChildMode: () -> Unit,
) {
  // Auto-poll live child status every 4 seconds while parent dashboard is visible
  LaunchedEffect(state.isLinked) {
    if (state.isLinked) {
      onRefresh()
      while (true) {
        delay(4_500L)
        onRefresh()
      }
    }
  }

  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // Top Header
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(42.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Filled.AdminPanelSettings,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        Column {
          Text(
            text = "Máy Cha Mẹ • Khóa từ xa",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
          )
          Text(
            text =
              if (state.isLinked) "Đang liên kết mã ${PairingCodeGenerator.formatSpaced(state.linkedPairCode)}"
              else "Kết nối với máy của con qua Internet",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (state.isLinked) {
        IconButton(
          onClick = onRefresh,
          enabled = !state.isLoading && !state.isSendingCommand,
        ) {
          Icon(imageVector = Icons.Filled.RestartAlt, contentDescription = "Làm mới")
        }
      }
    }

    if (!state.isLinked) {
      ParentConnectFormCard(
        isLoading = state.isLoading,
        errorMessage = state.errorMessage,
        onConnect = onConnect,
      )
    } else {
      ParentLiveControlContent(
        state = state,
        onSendLock = onSendLock,
        onDisconnect = onDisconnect,
      )
    }

    // Footer switch role link
    Box(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.Center,
    ) {
      TextButton(onClick = onSwitchToChildMode) {
        Text("Chuyển điện thoại này sang chế độ Máy của Con")
      }
    }
  }
}

@Composable
private fun ParentConnectFormCard(
  isLoading: Boolean,
  errorMessage: String?,
  onConnect: (pairCode: String, pin: String) -> Unit,
) {
  var pairCodeInput by rememberSaveable { mutableStateOf("") }
  var pinInput by rememberSaveable { mutableStateOf("") }

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Ghép nối với Máy của Con",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text =
          "Mở app Quản Lý Giờ YouTube trên điện thoại của con → xem Mã ghép nối 6 ký tự trên màn hình Tổng quan và nhập cùng Mã PIN 4 số của phụ huynh.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 19.sp,
      )

      OutlinedTextField(
        value = pairCodeInput,
        onValueChange = { raw ->
          val cleaned = PairingCodeGenerator.normalize(raw).take(6)
          pairCodeInput = cleaned
        },
        label = { Text("Mã ghép nối (6 ký tự, VD: AB23CD)") },
        singleLine = true,
        keyboardOptions =
          KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            keyboardType = KeyboardType.Ascii,
          ),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      )

      OutlinedTextField(
        value = pinInput,
        onValueChange = { raw ->
          pinInput = raw.filter { it.isDigit() }.take(4)
        },
        label = { Text("Mã PIN Phụ huynh (4 số)") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
      )

      if (errorMessage != null) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = errorMessage,
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      Button(
        onClick = { onConnect(pairCodeInput, pinInput) },
        enabled = !isLoading && pairCodeInput.length == 6 && pinInput.length == 4,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(16.dp),
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text("Đang kết nối...")
        } else {
          Icon(imageVector = Icons.Filled.Security, contentDescription = null)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Kết nối Máy Con", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParentLiveControlContent(
  state: RemoteParentUiState,
  onSendLock: (locked: Boolean, message: String) -> Unit,
  onDisconnect: () -> Unit,
) {
  val status = state.status
  var lockMessageInput by rememberSaveable { mutableStateOf("Đến giờ ngủ rồi con ơi!") }

  val quickMessages =
    listOf(
      "Đến giờ ngủ rồi con ơi!",
      "Đến giờ ăn cơm rồi!",
      "Học bài đi con nhé!",
      "Nghỉ mắt một lát nhé!",
    )

  if (state.errorMessage != null) {
    Surface(
      color = MaterialTheme.colorScheme.errorContainer,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = state.errorMessage,
        color = MaterialTheme.colorScheme.onErrorContainer,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(12.dp),
      )
    }
  }

  if (state.actionFeedback != null) {
    Surface(
      color = SafeEmerald.copy(alpha = 0.14f),
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = state.actionFeedback,
        color = SafeEmerald,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(12.dp),
      )
    }
  }

  // 1. Live Child Presence & Active YouTube Status Card
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column {
          Text(
            text = status?.childName ?: "Máy của bé",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
          )
          val seenText =
            when {
              status == null -> "Đang tải trạng thái..."
              status.isOnline ->
                if (status.lastSeenSecondsAgo <= 5) "Trực tuyến • vừa cập nhật"
                else "Trực tuyến • ${status.lastSeenSecondsAgo} giây trước"
              status.lastSeenSecondsAgo >= 0 ->
                "Ngoại tuyến • cập nhật ${formatAgoVi(status.lastSeenSecondsAgo)}"
              else -> "Chưa nhận được tín hiệu"
            }
          Text(
            text = seenText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        val onlineColor = if (status?.isOnline == true) SafeEmerald else Color.Gray
        Surface(
          color = onlineColor.copy(alpha = 0.14f),
          shape = RoundedCornerShape(50),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(onlineColor))
            Text(
              text = if (status?.isOnline == true) "Trực tuyến" else "Ngoại tuyến",
              color = onlineColor,
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            )
          }
        }
      }

      // Live Watching Indicator Banner
      val isWatching = status?.isWatchingYouTube == true
      val watchBg = if (isWatching) YouTubeRed.copy(alpha = 0.13f) else SafeEmerald.copy(alpha = 0.10f)
      val watchFg = if (isWatching) YouTubeRed else SafeEmerald
      Surface(
        color = watchBg,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector =
              if (isWatching) Icons.Filled.PlayCircleFilled else Icons.Filled.ChildCare,
            contentDescription = null,
            tint = watchFg,
          )
          Text(
            text =
              if (isWatching) {
                val appLabel = status?.activeAppName?.ifBlank { "YouTube" } ?: "YouTube"
                "Con ĐANG MỞ $appLabel ngay lúc này"
              } else {
                "Hiện con không mở YouTube / YouTube Kids"
              },
            color = watchFg,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    }
  }

  // 2. Today's Watch Time Card
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val watched = status?.watchedMinutes ?: 0
      val limit = (status?.effectiveLimitMinutes ?: 60).coerceAtLeast(1)
      val progress = (watched.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
      val barColor =
        when {
          watched >= limit -> DangerCoral
          progress >= 0.8f -> WarningAmber
          else -> SafeEmerald
        }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Thời gian xem hôm nay",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "$watched / $limit phút",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.ExtraBold,
          color = barColor,
        )
      }

      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
        color = barColor,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          color = YouTubeRed.copy(alpha = 0.10f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text = "YouTube",
              style = MaterialTheme.typography.labelSmall,
              color = YouTubeRed,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${status?.youtubeMinutes ?: 0} phút",
              fontSize = 18.sp,
              fontWeight = FontWeight.ExtraBold,
            )
          }
        }
        Surface(
          color = YouTubeKidsOrange.copy(alpha = 0.12f),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text(
              text = "YouTube Kids",
              style = MaterialTheme.typography.labelSmall,
              color = YouTubeKidsOrange,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${status?.youtubeKidsMinutes ?: 0} phút",
              fontSize = 18.sp,
              fontWeight = FontWeight.ExtraBold,
            )
          }
        }
      }
    }
  }

  // 3. Remote Lock Control Hero Card
  val isRemoteLocked = status?.remoteLocked == true
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Khóa YouTube từ xa",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.ExtraBold,
        )
        Surface(
          color =
            if (isRemoteLocked) DangerCoral.copy(alpha = 0.15f)
            else SafeEmerald.copy(alpha = 0.14f),
          shape = RoundedCornerShape(50),
        ) {
          Text(
            text = if (isRemoteLocked) "ĐANG KHÓA" else "ĐANG MỞ",
            color = if (isRemoteLocked) DangerCoral else SafeEmerald,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
          )
        }
      }

      if (isRemoteLocked) {
        Surface(
          color = DangerCoral.copy(alpha = 0.10f),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "YouTube & YouTube Kids trên máy con đang bị khóa ngay lập tức.",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Bold,
              color = DangerCoral,
            )
            val activeMsg = status?.remoteLockMessage.orEmpty()
            if (activeMsg.isNotBlank()) {
              Text(
                text = "Lời nhắn đang hiện: “$activeMsg”",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        Button(
          onClick = { onSendLock(false, "") },
          enabled = !state.isSendingCommand,
          modifier = Modifier.fillMaxWidth().height(54.dp),
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = SafeEmerald,
              contentColor = Color.White,
            ),
        ) {
          if (state.isSendingCommand) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = Color.White,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text("Đang mở khóa...")
          } else {
            Icon(imageVector = Icons.Filled.LockOpen, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("MỞ KHÓA YOUTUBE TỪ XA", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
          }
        }
      } else {
        Text(
          text = "Chọn nhanh hoặc nhập lời nhắn sẽ hiển thị trên màn hình khóa của con:",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          quickMessages.forEach { preset ->
            FilterChip(
              selected = lockMessageInput == preset,
              onClick = { lockMessageInput = preset },
              label = { Text(preset, fontSize = 12.sp) },
            )
          }
        }

        OutlinedTextField(
          value = lockMessageInput,
          onValueChange = { if (it.length <= 140) lockMessageInput = it },
          label = { Text("Lời nhắn gửi tới máy con") },
          placeholder = { Text("VD: Đến giờ ngủ rồi con ơi!") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(14.dp),
        )

        Button(
          onClick = { onSendLock(true, lockMessageInput) },
          enabled = !state.isSendingCommand,
          modifier = Modifier.fillMaxWidth().height(54.dp),
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = DangerCoral,
              contentColor = Color.White,
            ),
        ) {
          if (state.isSendingCommand) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = Color.White,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text("Đang gửi lệnh khóa...")
          } else {
            Icon(imageVector = Icons.Filled.Lock, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("KHÓA YOUTUBE NGAY LẬP TỨC", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
          }
        }
      }
    }
  }

  // Disconnect / switch child button
  OutlinedButton(
    onClick = onDisconnect,
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
  ) {
    Text("Ngắt kết nối / Nhập mã máy con khác", textAlign = TextAlign.Center)
  }
}

private fun formatAgoVi(secondsAgo: Int): String {
  return when {
    secondsAgo < 60 -> "$secondsAgo giây trước"
    secondsAgo < 3600 -> "${secondsAgo / 60} phút trước"
    else -> "${secondsAgo / 3600} giờ trước"
  }
}
