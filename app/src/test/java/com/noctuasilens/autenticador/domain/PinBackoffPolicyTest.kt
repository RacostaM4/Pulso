package com.noctuasilens.autenticador.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinBackoffPolicyTest {

    @Test
    fun firstFourFailuresDoNotTriggerLockout() {
        var state = PinBackoffState()
        val now = 1_000_000L
        repeat(4) { attempt ->
            state = PinBackoffPolicy.recordFailure(state, now)
            assertEquals(attempt + 1, state.failedAttempts)
            assertFalse(PinBackoffPolicy.isLockedOut(state, now))
            assertEquals(0L, PinBackoffPolicy.remainingLockoutMs(state, now))
        }
    }

    @Test
    fun fifthFailureTriggersThirtySecondsAndDoublesUpToFifteenMinutes() {
        val now = 5_000_000L
        val expectedCooldownsMs = listOf(
            30_000L,   // 5th failure -> 30s
            60_000L,   // 6th failure -> 60s
            120_000L,  // 7th failure -> 120s
            240_000L,  // 8th failure -> 240s
            480_000L,  // 9th failure -> 480s
            900_000L,  // 10th failure -> capped at 15 min
            900_000L,  // 11th failure -> stays capped at 15 min
        )

        var state = PinBackoffState(failedAttempts = 4, lockoutUntilMs = 0L)
        for (expected in expectedCooldownsMs) {
            state = PinBackoffPolicy.recordFailure(state, now)
            assertEquals(expected, PinBackoffPolicy.remainingLockoutMs(state, now))
            assertTrue(PinBackoffPolicy.isLockedOut(state, now))
        }
    }

    @Test
    fun lockoutExpiresAtExactDeadline() {
        val start = 10_000L
        val state = PinBackoffPolicy.recordFailure(PinBackoffState(failedAttempts = 4), start)
        assertTrue(PinBackoffPolicy.isLockedOut(state, start + 29_999L))
        assertFalse(PinBackoffPolicy.isLockedOut(state, start + 30_000L))
        assertEquals(0L, PinBackoffPolicy.remainingLockoutMs(state, start + 30_000L))
    }

    @Test
    fun clockRollbackClampsRemainingCooldownToMax() {
        val futureLockout = PinBackoffState(failedAttempts = 10, lockoutUntilMs = 999_999_999_999L)
        val remaining = PinBackoffPolicy.remainingLockoutMs(futureLockout, nowMs = 1_000L)
        assertEquals(PinBackoffPolicy.MAX_COOLDOWN_MS, remaining)
    }

    @Test
    fun resetClearsAttemptsAndLockout() {
        val cleared = PinBackoffPolicy.reset()
        assertEquals(0, cleared.failedAttempts)
        assertEquals(0L, cleared.lockoutUntilMs)
    }
}
