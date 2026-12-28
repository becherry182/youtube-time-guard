package com.antigravity.youtubetimeguard.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.antigravity.youtubetimeguard.MainActivity
import com.antigravity.youtubetimeguard.R
import com.antigravity.youtubetimeguard.permissions.PermissionHelper

object NotificationHelper {
  const val CHANNEL_MONITOR = "yt_guard_monitor_channel"
  const val CHANNEL_ALERTS = "yt_guard_alerts_channel"

  const val NOTIFICATION_ID_MONITOR = 1001
  const val NOTIFICATION_ID_EARLY_WARNING = 1002
  const val NOTIFICATION_ID_LIMIT_REACHED = 1003
  const val NOTIFICATION_ID_EYE_BREAK = 1004
  const val NOTIFICATION_ID_REMOTE_LOCK = 1005

  fun ensureChannelsCreated(context: Context) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    val monitorChannel =
      NotificationChannel(
        CHANNEL_MONITOR,
        "Trạng thái bảo vệ giờ xem YouTube",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Hiển thị trạng thái giám sát thời gian xem YouTube chạy nền"
        setShowBadge(false)
      }

    val alertChannel =
      NotificationChannel(
        CHANNEL_ALERTS,
        "Cảnh báo sắp hết giờ, khóa từ xa & nghỉ mắt",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Cảnh báo trước khi hết giờ, lệnh khóa từ xa của cha mẹ và nhắc nghỉ mắt"
        enableVibration(true)
      }

    manager.createNotificationChannel(monitorChannel)
    manager.createNotificationChannel(alertChannel)
  }

  fun buildOngoingMonitorNotification(
    context: Context,
    watchedMinutes: Int,
    limitMinutes: Int,
    remainingMinutes: Int,
    isRemoteLocked: Boolean = false,
  ): Notification {
    ensureChannelsCreated(context)
    val openAppIntent = createOpenMainPendingIntent(context)
    val statusText =
      when {
        isRemoteLocked -> "Cha mẹ đang khóa YouTube từ xa • Đã xem $watchedMinutes/$limitMinutes phút"
        remainingMinutes > 0 ->
          "Đã xem $watchedMinutes/$limitMinutes phút hôm nay • Còn $remainingMinutes phút"
        else -> "Đã hết giờ xem hôm nay ($watchedMinutes/$limitMinutes phút) • Đang khóa YouTube"
      }

    return NotificationCompat.Builder(context, CHANNEL_MONITOR)
      .setSmallIcon(R.drawable.ic_shield_notification)
      .setContentTitle("Quản Lý Giờ YouTube đang hoạt động")
      .setContentText(statusText)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openAppIntent)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .build()
  }

  fun sendEarlyWarningNotification(context: Context, remainingMinutes: Int) {
    if (!PermissionHelper.hasNotificationPermission(context)) return
    ensureChannelsCreated(context)
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_shield_notification)
        .setContentTitle("Sắp hết giờ xem YouTube!")
        .setContentText(
          "Chỉ còn khoảng $remainingMinutes phút xem hôm nay. Hãy chuẩn bị kết thúc video nhé!"
        )
        .setStyle(
          NotificationCompat.BigTextStyle()
            .bigText(
              "Chỉ còn khoảng $remainingMinutes phút xem YouTube/YouTube Kids trong ngày hôm nay. Khi hết giờ, màn hình YouTube sẽ tự động khóa lại."
            )
        )
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(createOpenMainPendingIntent(context))
        .build()

    manager.notify(NOTIFICATION_ID_EARLY_WARNING, notification)
  }

  fun sendRemoteLockNotification(context: Context, parentMessage: String) {
    if (!PermissionHelper.hasNotificationPermission(context)) return
    ensureChannelsCreated(context)
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val body =
      if (parentMessage.isNotBlank()) {
        "Lời nhắn từ cha mẹ: \"$parentMessage\""
      } else {
        "Cha mẹ đã tạm khóa YouTube & YouTube Kids từ xa. Hãy nghỉ ngơi nhé!"
      }

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_shield_notification)
        .setContentTitle("Cha mẹ đã khóa YouTube từ xa")
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(createOpenMainPendingIntent(context))
        .build()

    manager.notify(NOTIFICATION_ID_REMOTE_LOCK, notification)
  }

  fun sendEyeBreakNotification(context: Context, intervalMinutes: Int, breakSeconds: Int) {
    if (!PermissionHelper.hasNotificationPermission(context)) return
    ensureChannelsCreated(context)
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val breakMinText =
      if (breakSeconds >= 60) "${breakSeconds / 60} phút" else "$breakSeconds giây"

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_shield_notification)
        .setContentTitle("Đến giờ nghỉ mắt định kỳ!")
        .setContentText(
          "Bé đã xem liên tục $intervalMinutes phút. Hãy nghỉ mắt $breakMinText nhìn ra xa để bảo vệ thị lực."
        )
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(createOpenMainPendingIntent(context))
        .build()

    manager.notify(NOTIFICATION_ID_EYE_BREAK, notification)
  }

  fun sendLimitReachedFallbackNotification(context: Context, limitMinutes: Int) {
    if (!PermissionHelper.hasNotificationPermission(context)) return
    ensureChannelsCreated(context)
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    val lockIntent =
      Intent(context, LockScreenActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val fullScreenPendingIntent =
      PendingIntent.getActivity(
        context,
        202,
        lockIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_shield_notification)
        .setContentTitle("Đã hết $limitMinutes phút xem YouTube hôm nay")
        .setContentText("Chạm để mở màn hình quản lý hoặc xin thêm giờ từ phụ huynh.")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setFullScreenIntent(fullScreenPendingIntent, true)
        .setAutoCancel(true)
        .build()

    manager.notify(NOTIFICATION_ID_LIMIT_REACHED, notification)
  }

  private fun createOpenMainPendingIntent(context: Context): PendingIntent {
    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    return PendingIntent.getActivity(
      context,
      101,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
