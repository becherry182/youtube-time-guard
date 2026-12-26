package com.antigravity.youtubetimeguard.domain

import java.security.MessageDigest
import java.security.SecureRandom

object PinSecurityManager {
  const val PIN_LENGTH = 4
  const val MAX_FAILED_ATTEMPTS = 5
  const val LOCKOUT_DURATION_MS = 30_000L

  private val secureRandom = SecureRandom()

  fun isValidPinFormat(pin: String): Boolean {
    return pin.length == PIN_LENGTH && pin.all { it.isDigit() }
  }

  fun generateSalt(): String {
    val bytes = ByteArray(16)
    secureRandom.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun hashPin(pin: String, salt: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val payload = "$salt:$pin".toByteArray(Charsets.UTF_8)
    val hashed = digest.digest(payload)
    return hashed.joinToString("") { "%02x".format(it) }
  }

  fun verifyPin(inputPin: String, storedSalt: String, storedHash: String): Boolean {
    if (!isValidPinFormat(inputPin) || storedSalt.isBlank() || storedHash.isBlank()) {
      return false
    }
    val computed = hashPin(inputPin, storedSalt)
    return MessageDigest.isEqual(
      computed.toByteArray(Charsets.UTF_8),
      storedHash.toByteArray(Charsets.UTF_8),
    )
  }
}
