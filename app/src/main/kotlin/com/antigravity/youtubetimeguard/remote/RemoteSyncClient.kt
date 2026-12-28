package com.antigravity.youtubetimeguard.remote

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

object RemoteSyncClient {
  const val BASE_URL = "https://yt-guard-sync-299332169674.asia-southeast1.run.app"
  private const val CONNECT_TIMEOUT_MS = 8_000
  private const val READ_TIMEOUT_MS = 10_000

  fun syncChildState(payload: ChildSyncPayload): RemoteResult<ChildSyncResponse> {
    val body =
      JSONObject().apply {
        put("pairCode", payload.pairCode)
        put("childToken", payload.childToken)
        put("pinSalt", payload.pinSalt)
        put("pinHash", payload.pinHash)
        put("childName", payload.childName)
        put("youtubeMinutes", payload.youtubeMinutes)
        put("youtubeKidsMinutes", payload.youtubeKidsMinutes)
        put("watchedMinutes", payload.watchedMinutes)
        put("dailyLimitMinutes", payload.dailyLimitMinutes)
        put("bonusMinutesToday", payload.bonusMinutesToday)
        put("effectiveLimitMinutes", payload.effectiveLimitMinutes)
        put("isWatchingYouTube", payload.isWatchingYouTube)
        put("activeAppName", payload.activeAppName)
        put("isDailyLimitReached", payload.isDailyLimitReached)
        put("isEyeBreakActive", payload.isEyeBreakActive)
        put("appVersion", payload.appVersion)
      }

    return when (val resp = postJson("/api/child/sync", body)) {
      is RemoteResult.Error -> resp
      is RemoteResult.Success -> {
        val json = resp.data
        RemoteResult.Success(
          ChildSyncResponse(
            remoteLocked = json.optBoolean("remoteLocked", false),
            remoteLockMessage = json.optString("remoteLockMessage", ""),
            remoteLockedAtMs = json.optLong("remoteLockedAtMs", 0L),
            commandVersion = json.optLong("commandVersion", 0L),
            serverTimeMs = json.optLong("serverTimeMs", System.currentTimeMillis()),
          )
        )
      }
    }
  }

  fun acknowledgeLocalPinUnlock(
    pairCode: String,
    childToken: String,
    pin: String,
  ): RemoteResult<Long> {
    val body =
      JSONObject().apply {
        put("pairCode", pairCode)
        put("childToken", childToken)
        put("pin", pin)
      }
    return when (val resp = postJson("/api/child/ack-pin-unlock", body)) {
      is RemoteResult.Error -> resp
      is RemoteResult.Success -> RemoteResult.Success(resp.data.optLong("commandVersion", 0L))
    }
  }

  fun fetchParentStatus(pairCode: String, pin: String): RemoteResult<RemoteChildStatus> {
    val body =
      JSONObject().apply {
        put("pairCode", PairingCodeGenerator.normalize(pairCode))
        put("pin", pin)
      }
    return when (val resp = postJson("/api/parent/status", body)) {
      is RemoteResult.Error -> resp
      is RemoteResult.Success -> RemoteResult.Success(parseParentStatus(resp.data))
    }
  }

  fun setRemoteLock(
    pairCode: String,
    pin: String,
    locked: Boolean,
    message: String,
  ): RemoteResult<RemoteChildStatus> {
    val body =
      JSONObject().apply {
        put("pairCode", PairingCodeGenerator.normalize(pairCode))
        put("pin", pin)
        put("locked", locked)
        put("message", message.trim())
      }
    return when (val resp = postJson("/api/parent/lock", body)) {
      is RemoteResult.Error -> resp
      is RemoteResult.Success -> RemoteResult.Success(parseParentStatus(resp.data))
    }
  }

  private fun parseParentStatus(json: JSONObject): RemoteChildStatus {
    return RemoteChildStatus(
      pairCode = json.optString("pairCode", ""),
      childName = json.optString("childName", "Máy của bé"),
      youtubeMinutes = json.optInt("youtubeMinutes", 0),
      youtubeKidsMinutes = json.optInt("youtubeKidsMinutes", 0),
      watchedMinutes = json.optInt("watchedMinutes", 0),
      dailyLimitMinutes = json.optInt("dailyLimitMinutes", 60),
      bonusMinutesToday = json.optInt("bonusMinutesToday", 0),
      effectiveLimitMinutes = json.optInt("effectiveLimitMinutes", 60),
      isWatchingYouTube = json.optBoolean("isWatchingYouTube", false),
      activeAppName = json.optString("activeAppName", ""),
      isDailyLimitReached = json.optBoolean("isDailyLimitReached", false),
      isEyeBreakActive = json.optBoolean("isEyeBreakActive", false),
      isOnline = json.optBoolean("isOnline", false),
      lastSeenMs = json.optLong("lastSeenMs", 0L),
      lastSeenSecondsAgo = json.optInt("lastSeenSecondsAgo", -1),
      remoteLocked = json.optBoolean("remoteLocked", false),
      remoteLockMessage = json.optString("remoteLockMessage", ""),
      remoteLockedAtMs = json.optLong("remoteLockedAtMs", 0L),
      commandVersion = json.optLong("commandVersion", 0L),
    )
  }

  private fun postJson(path: String, payload: JSONObject): RemoteResult<JSONObject> {
    var conn: HttpURLConnection? = null
    return try {
      val url = URL(BASE_URL + path)
      conn =
        (url.openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          doInput = true
          doOutput = true
          setRequestProperty("Content-Type", "application/json; charset=utf-8")
          setRequestProperty("Accept", "application/json")
        }

      OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
        writer.write(payload.toString())
        writer.flush()
      }

      val statusCode = conn.responseCode
      val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
      val rawText =
        if (stream != null) {
          BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } else {
          ""
        }

      val json =
        try {
          if (rawText.isNotBlank()) JSONObject(rawText) else JSONObject()
        } catch (_: Exception) {
          JSONObject()
        }

      if (statusCode in 200..299 && json.optBoolean("ok", true)) {
        RemoteResult.Success(json)
      } else {
        val code = json.optString("error", "HTTP_$statusCode")
        val msg =
          json.optString("message", "").ifBlank {
            when (statusCode) {
              401 -> "Mã PIN không chính xác."
              404 -> "Không tìm thấy máy con với mã ghép nối này."
              429 -> "Thử sai quá nhiều lần. Vui lòng đợi 1 phút rồi thử lại."
              else -> "Không thể kết nối máy chủ đồng bộ (mã $statusCode)."
            }
          }
        RemoteResult.Error(code, msg)
      }
    } catch (_: Exception) {
      RemoteResult.Error(
        code = "NETWORK_ERROR",
        messageVi = "Không có kết nối mạng hoặc máy chủ đang bận. Vui lòng thử lại.",
      )
    } finally {
      conn?.disconnect()
    }
  }
}
