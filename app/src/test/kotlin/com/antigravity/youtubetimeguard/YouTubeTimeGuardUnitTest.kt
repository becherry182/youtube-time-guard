package com.antigravity.youtubetimeguard

import com.antigravity.youtubetimeguard.domain.ContinuousSessionTracker
import com.antigravity.youtubetimeguard.domain.MathChallengeGenerator
import com.antigravity.youtubetimeguard.domain.MathDifficulty
import com.antigravity.youtubetimeguard.domain.MonitoredApp
import com.antigravity.youtubetimeguard.domain.PinSecurityManager
import com.antigravity.youtubetimeguard.usage.RawEventType
import com.antigravity.youtubetimeguard.usage.RawUsageEvent
import com.antigravity.youtubetimeguard.usage.UsageIntervalCalculator
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeTimeGuardUnitTest {

  @Test
  fun pinSecurity_saltsAndVerifiesCorrectly() {
    assertFalse(PinSecurityManager.isValidPinFormat("123"))
    assertFalse(PinSecurityManager.isValidPinFormat("12a4"))
    assertTrue(PinSecurityManager.isValidPinFormat("2580"))

    val salt1 = PinSecurityManager.generateSalt()
    val salt2 = PinSecurityManager.generateSalt()
    val hash1 = PinSecurityManager.hashPin("2580", salt1)
    val hash2 = PinSecurityManager.hashPin("2580", salt2)

    assertFalse("Different salts must yield different hashes", hash1 == hash2)
    assertTrue(PinSecurityManager.verifyPin("2580", salt1, hash1))
    assertFalse(PinSecurityManager.verifyPin("0000", salt1, hash1))
  }

  @Test
  fun mathChallengeGenerator_producesValidAnswersAcrossAllDifficulties() {
    val rng = Random(42)
    MathDifficulty.entries.forEach { difficulty ->
      repeat(50) {
        val problem = MathChallengeGenerator.generate(difficulty, rng)
        assertTrue(problem.expression.endsWith("= ?"))
        assertTrue(problem.checkAnswer(problem.expectedAnswer.toString()))
        assertFalse(problem.checkAnswer((problem.expectedAnswer + 1).toString()))
      }
    }
  }

  @Test
  fun continuousSessionTracker_triggersEyeBreakAndResetsAfterCountdown() {
    val tracker = ContinuousSessionTracker()
    var now = 1_000_000L

    // Initial tick
    tracker.onTick(
      nowEpochMs = now,
      isWatchingMonitoredApp = true,
      eyeBreakEnabled = true,
      intervalMinutes = 1, // 60s for test
      breakDurationSeconds = 30,
    )

    // Watch for 50s in 10s ticks -> not yet triggered
    repeat(5) {
      now += 10_000L
      val state =
        tracker.onTick(
          nowEpochMs = now,
          isWatchingMonitoredApp = true,
          eyeBreakEnabled = true,
          intervalMinutes = 1,
          breakDurationSeconds = 30,
        )
      assertFalse(state.isEyeBreakActive)
    }

    // Brief 10s switch away does NOT reset accumulated 50s
    now += 10_000L
    val briefAway =
      tracker.onTick(
        nowEpochMs = now,
        isWatchingMonitoredApp = false,
        eyeBreakEnabled = true,
        intervalMinutes = 1,
        breakDurationSeconds = 30,
      )
    assertEquals(50_000L, briefAway.continuousWatchedMs)

    // Resume watching for 10s -> reaches 60s threshold -> triggers 30s eye break!
    now += 10_000L
    val triggered =
      tracker.onTick(
        nowEpochMs = now,
        isWatchingMonitoredApp = true,
        eyeBreakEnabled = true,
        intervalMinutes = 1,
        breakDurationSeconds = 30,
      )
    assertTrue(triggered.isEyeBreakActive)
    assertEquals(30, triggered.breakRemainingSeconds)

    // Advance 31s -> countdown completes and resets session
    now += 31_000L
    val finished =
      tracker.onTick(
        nowEpochMs = now,
        isWatchingMonitoredApp = false,
        eyeBreakEnabled = true,
        intervalMinutes = 1,
        breakDurationSeconds = 30,
      )
    assertFalse(finished.isEyeBreakActive)
    assertEquals(0L, finished.continuousWatchedMs)
  }

  @Test
  fun usageIntervalCalculator_handlesMidnightClippingAppSwitchesAndScreenOff() {
    val yt = MonitoredApp.YOUTUBE.packageName
    val kids = MonitoredApp.YOUTUBE_KIDS.packageName
    val launcher = "com.google.android.apps.nexuslauncher"
    val targets = setOf(yt, kids)

    val midnight = 10_000_000L
    val endWindow = midnight + 60 * 60_000L // +60 minutes

    val events =
      listOf(
        // Session started 10 mins before midnight, paused 15 mins after midnight -> only 15 mins count today
        RawUsageEvent(yt, midnight - 10 * 60_000L, RawEventType.RESUMED),
        RawUsageEvent(yt, midnight + 15 * 60_000L, RawEventType.PAUSED),
        // YouTube Kids resumed at +20m, switched to Launcher at +32m without explicit PAUSED -> 12 mins
        RawUsageEvent(kids, midnight + 20 * 60_000L, RawEventType.RESUMED),
        RawUsageEvent(launcher, midnight + 32 * 60_000L, RawEventType.RESUMED),
        // YouTube resumed at +40m, screen turned off at +50m -> 10 mins
        RawUsageEvent(yt, midnight + 40 * 60_000L, RawEventType.RESUMED),
        RawUsageEvent("android", midnight + 50 * 60_000L, RawEventType.SCREEN_OFF),
      )

    val durations =
      UsageIntervalCalculator.calculateDurationsByPackage(
        events = events,
        targetPackages = targets,
        windowStartMs = midnight,
        windowEndMs = endWindow,
      )

    assertEquals(25 * 60_000L, durations[yt])
    assertEquals(12 * 60_000L, durations[kids])
  }

  @Test
  fun usageIntervalCalculator_ignoresDelayedPauseFromPreviousActivityInSamePackage() {
    val yt = MonitoredApp.YOUTUBE.packageName
    val targets = setOf(yt)
    val start = 20_000_000L
    val end = start + 30 * 60_000L

    val events =
      listOf(
        RawUsageEvent(yt, start, RawEventType.RESUMED, "com.youtube.HomeActivity"),
        // User opens video player activity; HomeActivity fires delayed PAUSED 2 seconds later
        RawUsageEvent(yt, start + 5 * 60_000L, RawEventType.RESUMED, "com.youtube.WatchActivity"),
        RawUsageEvent(yt, start + 5 * 60_000L + 2_000L, RawEventType.PAUSED, "com.youtube.HomeActivity"),
        // User finally pauses WatchActivity at +20m
        RawUsageEvent(yt, start + 20 * 60_000L, RawEventType.PAUSED, "com.youtube.WatchActivity"),
      )

    val durations =
      UsageIntervalCalculator.calculateDurationsByPackage(
        events = events,
        targetPackages = targets,
        windowStartMs = start,
        windowEndMs = end,
      )

    assertEquals(20 * 60_000L, durations[yt])
  }

  @Test
  fun pairingCodeGenerator_generatesValidUnambiguousCodesAndFormatsCleanly() {
    repeat(50) {
      val code = com.antigravity.youtubetimeguard.remote.PairingCodeGenerator.generateCode()
      assertEquals(6, code.length)
      assertTrue(com.antigravity.youtubetimeguard.remote.PairingCodeGenerator.isValidCode(code))
      assertFalse(code.contains('0') || code.contains('O') || code.contains('1') || code.contains('I'))
    }
    assertEquals("AB23CD", com.antigravity.youtubetimeguard.remote.PairingCodeGenerator.normalize(" ab2-3cd "))
    assertEquals("AB2 3CD", com.antigravity.youtubetimeguard.remote.PairingCodeGenerator.formatSpaced("ab23cd"))
    assertFalse(com.antigravity.youtubetimeguard.remote.PairingCodeGenerator.isValidCode("AB23C"))
  }
}
