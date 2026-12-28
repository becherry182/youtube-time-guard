package com.antigravity.youtubetimeguard.remote

import java.security.SecureRandom

enum class DeviceRole {
  UNSET,
  CHILD,
  PARENT,
}

data class ChildSyncPayload(
  val pairCode: String,
  val childToken: String,
  val pinSalt: String,
  val pinHash: String,
  val childName: String,
  val youtubeMinutes: Int,
  val youtubeKidsMinutes: Int,
  val watchedMinutes: Int,
  val dailyLimitMinutes: Int,
  val bonusMinutesToday: Int,
  val effectiveLimitMinutes: Int,
  val isWatchingYouTube: Boolean,
  val activeAppName: String,
  val isDailyLimitReached: Boolean,
  val isEyeBreakActive: Boolean,
  val appVersion: String = "1.1.0",
)

data class ChildSyncResponse(
  val remoteLocked: Boolean,
  val remoteLockMessage: String,
  val remoteLockedAtMs: Long,
  val commandVersion: Long,
  val serverTimeMs: Long,
)

data class RemoteChildStatus(
  val pairCode: String,
  val childName: String,
  val youtubeMinutes: Int,
  val youtubeKidsMinutes: Int,
  val watchedMinutes: Int,
  val dailyLimitMinutes: Int,
  val bonusMinutesToday: Int,
  val effectiveLimitMinutes: Int,
  val isWatchingYouTube: Boolean,
  val activeAppName: String,
  val isDailyLimitReached: Boolean,
  val isEyeBreakActive: Boolean,
  val isOnline: Boolean,
  val lastSeenMs: Long,
  val lastSeenSecondsAgo: Int,
  val remoteLocked: Boolean,
  val remoteLockMessage: String,
  val remoteLockedAtMs: Long,
  val commandVersion: Long,
)

sealed interface RemoteResult<out T> {
  data class Success<T>(val data: T) : RemoteResult<T>
  data class Error(val code: String, val messageVi: String) : RemoteResult<Nothing>
}

object PairingCodeGenerator {
  private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
  const val CODE_LENGTH = 6
  private val random = SecureRandom()

  fun generateCode(): String {
    return buildString(CODE_LENGTH) {
      repeat(CODE_LENGTH) {
        append(ALPHABET[random.nextInt(ALPHABET.length)])
      }
    }
  }

  fun generateDeviceToken(): String {
    val bytes = ByteArray(24)
    random.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun normalize(raw: String): String {
    return raw.trim().uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
  }

  fun isValidCode(code: String): Boolean {
    val norm = normalize(code)
    return norm.length == CODE_LENGTH && norm.all { it in ALPHABET }
  }

  fun formatSpaced(code: String): String {
    val norm = normalize(code)
    return if (norm.length == 6) "${norm.substring(0, 3)} ${norm.substring(3)}" else norm
  }
}
