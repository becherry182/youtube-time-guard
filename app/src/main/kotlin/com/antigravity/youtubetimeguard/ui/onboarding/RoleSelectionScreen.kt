package com.antigravity.youtubetimeguard.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.youtubetimeguard.remote.DeviceRole
import com.antigravity.youtubetimeguard.ui.theme.SafeEmerald
import com.antigravity.youtubetimeguard.ui.theme.YouTubeRed

@Composable
fun RoleSelectionScreen(
  onSelectRole: (DeviceRole) -> Unit,
) {
  Column(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 22.dp, vertical = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    Spacer(modifier = Modifier.height(10.dp))

    Box(
      modifier =
        Modifier.size(76.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.Filled.Security,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(40.dp),
      )
    }

    Text(
      text = "Quản Lý Giờ YouTube",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.ExtraBold,
      textAlign = TextAlign.Center,
    )

    Text(
      text = "Chọn vai trò cho chiếc điện thoại này. Bạn luôn có thể đổi lại sau trong phần Cài đặt.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(4.dp))

    RoleOptionCard(
      title = "Đây là MÁY CỦA CON",
      badge = "Cài đặt bảo vệ & giới hạn",
      description =
        "• Đo giờ xem YouTube & YouTube Kids theo ngày\n" +
          "• Tự khóa màn hình khi hết giờ hoặc khi cha mẹ khóa từ xa\n" +
          "• Tạo Mã ghép nối 6 ký tự để liên kết với máy cha mẹ",
      icon = Icons.Filled.ChildCare,
      accent = YouTubeRed,
      onClick = { onSelectRole(DeviceRole.CHILD) },
    )

    RoleOptionCard(
      title = "Đây là MÁY CHA MẸ",
      badge = "Điều khiển & Khóa từ xa",
      description =
        "• Nhập Mã ghép nối 6 ký tự + Mã PIN từ máy con\n" +
          "• Xem trực tiếp số phút con đã xem & có đang mở YouTube không\n" +
          "• Bấm KHÓA / MỞ KHÓA YouTube từ xa kèm lời nhắn ngay lập tức",
      icon = Icons.Filled.AdminPanelSettings,
      accent = SafeEmerald,
      onClick = { onSelectRole(DeviceRole.PARENT) },
    )
  }
}

@Composable
private fun RoleOptionCard(
  title: String,
  badge: String,
  description: String,
  icon: ImageVector,
  accent: Color,
  onClick: () -> Unit,
) {
  Card(
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick),
    shape = RoundedCornerShape(24.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(
          modifier =
            Modifier.size(52.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(28.dp),
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
          )
          Surface(
            color = accent.copy(alpha = 0.14f),
            shape = RoundedCornerShape(50),
          ) {
            Text(
              text = badge,
              color = accent,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
          }
        }
      }

      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        lineHeight = 20.sp,
      )
    }
  }
}
