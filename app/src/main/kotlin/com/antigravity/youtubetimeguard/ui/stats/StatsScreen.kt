package com.antigravity.youtubetimeguard.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.youtubetimeguard.ui.theme.DangerCoral
import com.antigravity.youtubetimeguard.ui.theme.SafeEmerald
import com.antigravity.youtubetimeguard.ui.theme.YouTubeKidsOrange
import com.antigravity.youtubetimeguard.ui.theme.YouTubeRed
import com.antigravity.youtubetimeguard.ui.theme.YouTubeTimeGuardTheme
import com.antigravity.youtubetimeguard.usage.DailyUsageRecord
import java.time.LocalDate

@Composable
fun StatsScreen(
  history: List<DailyUsageRecord>,
  dailyLimitMinutes: Int,
  hasUsagePermission: Boolean,
  modifier: Modifier = Modifier,
) {
  val records =
    if (history.isNotEmpty()) history
    else emptySevenDayPlaceholder(dailyLimitMinutes)

  var selectedIndex by remember(records.size) { mutableIntStateOf(records.lastIndex.coerceAtLeast(0)) }
  val safeIndex = selectedIndex.coerceIn(0, records.lastIndex)
  val selectedRecord = records[safeIndex]

  val totalWeekMinutes = records.sumOf { it.totalMinutes }
  val avgMinutes = if (records.isNotEmpty()) totalWeekMinutes / records.size else 0
  val withinLimitDays = records.count { it.isWithinLimit }

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Column {
      Text(
        text = "Thống kê 7 ngày gần nhất",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold,
      )
      Text(
        text =
          if (hasUsagePermission) "Chạm vào từng cột ngày để xem chi tiết YouTube & YouTube Kids"
          else "Hãy cấp quyền Truy cập dữ liệu sử dụng để xem thống kê thực tế",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // 3 KPI Summary Cards
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      KpiCard(
        modifier = Modifier.weight(1f),
        label = "Tổng 7 ngày",
        value = formatMinutesCompact(totalWeekMinutes),
        accent = MaterialTheme.colorScheme.primary,
      )
      KpiCard(
        modifier = Modifier.weight(1f),
        label = "TB mỗi ngày",
        value = "${avgMinutes}p",
        accent = YouTubeRed,
      )
      KpiCard(
        modifier = Modifier.weight(1f),
        label = "Đạt mục tiêu",
        value = "$withinLimitDays/7 ngày",
        accent = SafeEmerald,
      )
    }

    // Stacked 7-Day Bar Chart Card
    Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Biểu đồ thời lượng xem",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Giới hạn: ${dailyLimitMinutes}p/ngày",
            style = MaterialTheme.typography.labelMedium,
            color = SafeEmerald,
            fontWeight = FontWeight.Bold,
          )
        }

        SevenDayStackedBarChart(
          records = records,
          dailyLimitMinutes = dailyLimitMinutes,
          selectedIndex = safeIndex,
          onSelectDay = { selectedIndex = it },
        )

        // Legend
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          LegendDot(color = YouTubeRed, text = "YouTube")
          LegendDot(color = YouTubeKidsOrange, text = "YouTube Kids")
          LegendDot(color = SafeEmerald, text = "Giới hạn ngày")
        }
      }
    }

    // Selected Day Detail Card
    SelectedDayDetailCard(record = selectedRecord)

    // Daily Log Table Card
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
          text = "Nhật ký từng ngày",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )

        records.reversed().forEachIndexed { idx, rec ->
          if (idx > 0) {
            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
          }
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .clickable { selectedIndex = records.indexOf(rec) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column {
              Text(
                text = "${rec.shortDayLabel} (${rec.fullDateLabel})",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = "YouTube: ${rec.youtubeMinutes}p • YT Kids: ${rec.youtubeKidsMinutes}p",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = "${rec.totalMinutes}/${rec.targetLimitMinutes}p",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = if (rec.isWithinLimit) SafeEmerald else DangerCoral,
              )
              Icon(
                imageVector =
                  if (rec.isWithinLimit) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = if (rec.isWithinLimit) SafeEmerald else DangerCoral,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun KpiCard(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier,
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = value,
        fontSize = 18.sp,
        fontWeight = FontWeight.ExtraBold,
        color = accent,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun SevenDayStackedBarChart(
  records: List<DailyUsageRecord>,
  dailyLimitMinutes: Int,
  selectedIndex: Int,
  onSelectDay: (Int) -> Unit,
) {
  val maxDataMinutes = records.maxOfOrNull { it.totalMinutes } ?: 0
  val chartScaleMax = maxOf(maxDataMinutes, dailyLimitMinutes, 30) * 1.18f
  val trackBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
  val selectedHighlight = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)

  Box(modifier = Modifier.fillMaxWidth().height(200.dp)) {
    // Dashed horizontal target limit line across chart area
    Canvas(modifier = Modifier.fillMaxSize().padding(top = 22.dp, bottom = 28.dp)) {
      val chartHeight = size.height
      val limitRatio = (dailyLimitMinutes.toFloat() / chartScaleMax).coerceIn(0f, 1f)
      val limitY = chartHeight * (1f - limitRatio)
      drawLine(
        color = SafeEmerald,
        start = Offset(0f, limitY),
        end = Offset(size.width, limitY),
        strokeWidth = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
      )
    }

    Row(
      modifier = Modifier.fillMaxSize(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.Bottom,
    ) {
      records.forEachIndexed { index, record ->
        val isSelected = index == selectedIndex
        Column(
          modifier =
            Modifier.weight(1f)
              .fillMaxHeight()
              .clip(RoundedCornerShape(12.dp))
              .background(if (isSelected) selectedHighlight else Color.Transparent)
              .clickable { onSelectDay(index) }
              .padding(horizontal = 4.dp, vertical = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "${record.totalMinutes}p",
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
            color =
              if (record.isWithinLimit) MaterialTheme.colorScheme.onSurfaceVariant
              else DangerCoral,
          )

          Spacer(modifier = Modifier.height(4.dp))

          Canvas(modifier = Modifier.weight(1f).width(22.dp)) {
            val barWidth = size.width
            val fullHeight = size.height
            val corner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            // Background slot
            drawRoundRect(
              color = trackBg,
              topLeft = Offset.Zero,
              size = Size(barWidth, fullHeight),
              cornerRadius = corner,
            )

            val ytHeight =
              ((record.youtubeMinutes.toFloat() / chartScaleMax) * fullHeight).coerceIn(
                0f,
                fullHeight,
              )
            val kidsHeight =
              ((record.youtubeKidsMinutes.toFloat() / chartScaleMax) * fullHeight).coerceIn(
                0f,
                fullHeight - ytHeight,
              )

            // Bottom stack: YouTube
            if (ytHeight > 0f) {
              drawRoundRect(
                color = YouTubeRed,
                topLeft = Offset(0f, fullHeight - ytHeight),
                size = Size(barWidth, ytHeight),
                cornerRadius = corner,
              )
            }

            // Top stack: YouTube Kids
            if (kidsHeight > 0f) {
              drawRoundRect(
                color = YouTubeKidsOrange,
                topLeft = Offset(0f, fullHeight - ytHeight - kidsHeight),
                size = Size(barWidth, kidsHeight),
                cornerRadius = corner,
              )
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          Text(
            text = record.shortDayLabel,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
            color =
              if (isSelected) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }
}

@Composable
private fun LegendDot(color: Color, text: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun SelectedDayDetailCard(record: DailyUsageRecord) {
  val statusColor = if (record.isWithinLimit) SafeEmerald else DangerCoral
  val statusText = if (record.isWithinLimit) "Trong giới hạn cho phép" else "Vượt giới hạn ngày"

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
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Chi tiết ${record.shortDayLabel} (${record.fullDateLabel})",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
        )
        Surface(
          color = statusColor.copy(alpha = 0.14f),
          shape = RoundedCornerShape(50),
        ) {
          Text(
            text = statusText,
            color = statusColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Text(
        text =
          "Tổng cộng: ${record.totalMinutes} phút / Giới hạn ${record.targetLimitMinutes} phút\n" +
            "• YouTube: ${record.youtubeMinutes} phút\n" +
            "• YouTube Kids: ${record.youtubeKidsMinutes} phút",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

private fun formatMinutesCompact(totalMinutes: Int): String {
  val h = totalMinutes / 60
  val m = totalMinutes % 60
  return if (h > 0) "${h}g ${m}p" else "${m}p"
}

private fun emptySevenDayPlaceholder(limitMinutes: Int): List<DailyUsageRecord> {
  val today = LocalDate.now()
  return (6 downTo 0).map { daysAgo ->
    val d = today.minusDays(daysAgo.toLong())
    DailyUsageRecord(
      date = d,
      shortDayLabel = if (daysAgo == 0) "H.nay" else "T${d.dayOfWeek.value}",
      fullDateLabel = "%02d/%02d".format(d.dayOfMonth, d.monthValue),
      youtubeMinutes = 0,
      youtubeKidsMinutes = 0,
      targetLimitMinutes = limitMinutes,
    )
  }
}

@Preview(showBackground = true)
@Composable
fun StatsScreenPreview() {
  val today = LocalDate.now()
  val sample =
    listOf(
      DailyUsageRecord(today.minusDays(6), "T2", "20/12", 30, 15, 60),
      DailyUsageRecord(today.minusDays(5), "T3", "21/12", 42, 10, 60),
      DailyUsageRecord(today.minusDays(4), "T4", "22/12", 50, 20, 60),
      DailyUsageRecord(today.minusDays(3), "T5", "23/12", 25, 12, 60),
      DailyUsageRecord(today.minusDays(2), "T6", "24/12", 35, 18, 60),
      DailyUsageRecord(today.minusDays(1), "T7", "25/12", 40, 15, 60),
      DailyUsageRecord(today, "H.nay", "26/12", 22, 14, 60),
    )
  YouTubeTimeGuardTheme {
    StatsScreen(
      history = sample,
      dailyLimitMinutes = 60,
      hasUsagePermission = true,
    )
  }
}
