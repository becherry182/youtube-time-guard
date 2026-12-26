package com.antigravity.youtubetimeguard.usage

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import com.antigravity.youtubetimeguard.data.GuardConfig
import com.antigravity.youtubetimeguard.data.GuardRepository
import com.antigravity.youtubetimeguard.domain.MonitoredApp
import com.antigravity.youtubetimeguard.permissions.PermissionHelper
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class TodayUsageSummary(
  val youtubeMs: Long = 0L,
  val youtubeKidsMs: Long = 0L,
  val activeTrackedMs: Long = 0L,
  val effectiveLimitMs: Long = 60 * 60_000L,
  val hasUsagePermission: Boolean = false,
) {
  val totalAllYouTubeMs: Long
    get() = youtubeMs + youtubeKidsMs

  val remainingMs: Long
    get() = (effectiveLimitMs - activeTrackedMs).coerceAtLeast(0L)

  val isLimitReached: Boolean
    get() = hasUsagePermission && activeTrackedMs >= effectiveLimitMs

  val progressFraction: Float
    get() =
      if (effectiveLimitMs <= 0L) 1f
      else (activeTrackedMs.toFloat() / effectiveLimitMs.toFloat()).coerceIn(0f, 1f)

  val watchedMinutes: Int
    get() = (activeTrackedMs / 60_000L).toInt()

  val remainingMinutesCeil: Int
    get() = ((remainingMs + 59_999L) / 60_000L).toInt()
}

data class DailyUsageRecord(
  val date: LocalDate,
  val shortDayLabel: String,
  val fullDateLabel: String,
  val youtubeMinutes: Int,
  val youtubeKidsMinutes: Int,
  val targetLimitMinutes: Int,
) {
  val totalMinutes: Int
    get() = youtubeMinutes + youtubeKidsMinutes

  val isWithinLimit: Boolean
    get() = totalMinutes <= targetLimitMinutes
}

class UsageTracker(private val context: Context) {
  private val appContext = context.applicationContext
  private val usageStatsManager =
    appContext.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
  private val powerManager =
    appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
  private val repository = GuardRepository.getInstance(appContext)

  fun getTodaySummary(config: GuardConfig = repository.currentConfig): TodayUsageSummary {
    val hasPerm = PermissionHelper.hasUsageStatsPermission(appContext)
    if (!hasPerm) {
      return TodayUsageSummary(
        effectiveLimitMs = config.effectiveDailyLimitMs,
        hasUsagePermission = false,
      )
    }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val startOfDayMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
    val nowMs = System.currentTimeMillis()

    val durations = queryYouTubeDurations(startOfDayMs, nowMs, today.toString())
    val ytMs = durations[MonitoredApp.YOUTUBE.packageName] ?: 0L
    val kidsMs = durations[MonitoredApp.YOUTUBE_KIDS.packageName] ?: 0L

    repository.saveDailyWatchedSnapshot(today.toString(), ytMs, kidsMs)

    val trackedMs =
      (if (config.monitorYouTube) ytMs else 0L) +
        (if (config.monitorYouTubeKids) kidsMs else 0L)

    return TodayUsageSummary(
      youtubeMs = ytMs,
      youtubeKidsMs = kidsMs,
      activeTrackedMs = trackedMs,
      effectiveLimitMs = config.effectiveDailyLimitMs,
      hasUsagePermission = true,
    )
  }

  fun getSevenDayHistory(config: GuardConfig = repository.currentConfig): List<DailyUsageRecord> {
    val hasPerm = PermissionHelper.hasUsageStatsPermission(appContext)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val nowMs = System.currentTimeMillis()
    val fullFormatter = DateTimeFormatter.ofPattern("dd/MM")

    return (6 downTo 0).map { daysAgo ->
      val date = today.minusDays(daysAgo.toLong())
      val startMs = date.atStartOfDay(zone).toInstant().toEpochMilli()
      val endMs =
        if (daysAgo == 0) nowMs
        else date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

      val durations =
        if (hasPerm) {
          queryYouTubeDurations(startMs, endMs, date.toString())
        } else {
          emptyMap()
        }

      val ytMin = ((durations[MonitoredApp.YOUTUBE.packageName] ?: 0L) / 60_000L).toInt()
      val kidsMin = ((durations[MonitoredApp.YOUTUBE_KIDS.packageName] ?: 0L) / 60_000L).toInt()

      val dayLabel =
        if (daysAgo == 0) {
          "H.nay"
        } else {
          when (date.dayOfWeek.value) {
            1 -> "T2"
            2 -> "T3"
            3 -> "T4"
            4 -> "T5"
            5 -> "T6"
            6 -> "T7"
            else -> "CN"
          }
        }

      DailyUsageRecord(
        date = date,
        shortDayLabel = dayLabel,
        fullDateLabel = date.format(fullFormatter),
        youtubeMinutes = ytMin,
        youtubeKidsMinutes = kidsMin,
        targetLimitMinutes =
          if (daysAgo == 0) config.effectiveDailyLimitMinutes else config.dailyLimitMinutes,
      )
    }
  }

  /**
   * Detects which package is currently in the foreground when the device screen is interactive.
   * Uses a 4-hour lookback and tracks per-(package, className) resumes so intra-app activity
   * switches or long uninterrupted videos never falsely clear YouTube detection.
   */
  fun getCurrentForegroundPackage(): String? {
    if (!powerManager.isInteractive) return null
    if (!PermissionHelper.hasUsageStatsPermission(appContext)) return null

    return try {
      val now = System.currentTimeMillis()
      val lookbackStart = now - 4 * 60 * 60 * 1000L
      val usageEvents = usageStatsManager.queryEvents(lookbackStart, now) ?: return null

      var currentForegroundPkg: String? = null
      var currentForegroundCls: String = ""
      val event = UsageEvents.Event()

      while (usageEvents.hasNextEvent()) {
        usageEvents.getNextEvent(event)
        val pkg = event.packageName ?: continue
        val cls = event.className ?: ""
        when (event.eventType) {
          UsageEvents.Event.ACTIVITY_RESUMED -> {
            currentForegroundPkg = pkg
            currentForegroundCls = cls
          }
          UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
            currentForegroundPkg = null
            currentForegroundCls = ""
          }
          UsageEvents.Event.ACTIVITY_PAUSED,
          UsageEvents.Event.ACTIVITY_STOPPED -> {
            if (
              currentForegroundPkg == pkg &&
                (cls.isEmpty() || currentForegroundCls.isEmpty() || cls == currentForegroundCls)
            ) {
              currentForegroundPkg = null
              currentForegroundCls = ""
            }
          }
        }
      }
      currentForegroundPkg
    } catch (_: Exception) {
      null
    }
  }

  private fun queryYouTubeDurations(
    startMs: Long,
    endMs: Long,
    dateKey: String,
  ): Map<String, Long> {
    val targets =
      setOf(
        MonitoredApp.YOUTUBE.packageName,
        MonitoredApp.YOUTUBE_KIDS.packageName,
      )
    val rawEvents = mutableListOf<RawUsageEvent>()
    try {
      // Query 2 hours earlier than startMs so sessions already running across midnight are captured
      val queryStart = (startMs - 2 * 60 * 60 * 1000L).coerceAtLeast(0L)
      val usageEvents = usageStatsManager.queryEvents(queryStart, endMs)
      if (usageEvents != null) {
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
          usageEvents.getNextEvent(event)
          val pkg = event.packageName ?: continue
          val cls = event.className ?: ""
          when (event.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> {
              rawEvents.add(RawUsageEvent(pkg, event.timeStamp, RawEventType.RESUMED, cls))
            }
            UsageEvents.Event.ACTIVITY_PAUSED -> {
              rawEvents.add(RawUsageEvent(pkg, event.timeStamp, RawEventType.PAUSED, cls))
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
              rawEvents.add(RawUsageEvent(pkg, event.timeStamp, RawEventType.SCREEN_OFF, cls))
            }
          }
        }
      }
    } catch (_: Exception) {
      // Fall back to saved snapshots if OEM throws on UsageEvents query
    }

    val calculated =
      UsageIntervalCalculator.calculateDurationsByPackage(
        events = rawEvents,
        targetPackages = targets,
        windowStartMs = startMs,
        windowEndMs = endMs,
      )

    val (savedYt, savedKids) = repository.getSavedDailySnapshot(dateKey)
    val yt = maxOf(calculated[MonitoredApp.YOUTUBE.packageName] ?: 0L, savedYt)
    val kids = maxOf(calculated[MonitoredApp.YOUTUBE_KIDS.packageName] ?: 0L, savedKids)

    return mapOf(
      MonitoredApp.YOUTUBE.packageName to yt,
      MonitoredApp.YOUTUBE_KIDS.packageName to kids,
    )
  }
}
