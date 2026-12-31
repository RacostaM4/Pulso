package com.noctuasilens.autenticador.domain

/**
 * Persisted PIN attempt exponential backoff state.
 */
data class PinBackoffState(
    val failedAttempts: Int = 0,
    val lockoutUntilMs: Long = 0L,
)

/**
 * Pure JVM exponential backoff policy for consecutive invalid PIN attempts:
 * - Attempts 1..4: no cooldown
 * - Attempt 5: 30s cooldown
 * - Each subsequent invalid attempt doubles cooldown up to 15 minutes (900s).
 */
object PinBackoffPolicy {

    const val FREE_ATTEMPTS = 5
    const val BASE_COOLDOWN_MS = 30_000L
    const val MAX_COOLDOWN_MS = 15 * 60_000L

    fun remainingLockoutMs(state: PinBackoffState, nowMs: Long): Long {
        if (state.lockoutUntilMs <= nowMs) return 0L
        return (state.lockoutUntilMs - nowMs).coerceAtMost(MAX_COOLDOWN_MS)
    }

    fun isLockedOut(state: PinBackoffState, nowMs: Long): Boolean =
        remainingLockoutMs(state, nowMs) > 0L

    fun cooldownForFailures(failedAttempts: Int): Long {
        if (failedAttempts < FREE_ATTEMPTS) return 0L
        val exponent = (failedAttempts - FREE_ATTEMPTS).coerceAtMost(10)
        val multiplier = 1L shl exponent
        return (BASE_COOLDOWN_MS * multiplier).coerceAtMost(MAX_COOLDOWN_MS)
    }

    fun recordFailure(state: PinBackoffState, nowMs: Long): PinBackoffState {
        val nextFailures = state.failedAttempts.coerceAtLeast(0).coerceAtMost(1_000_000) + 1
        val cooldown = cooldownForFailures(nextFailures)
        val until = if (cooldown > 0L) nowMs + cooldown else 0L
        return PinBackoffState(failedAttempts = nextFailures, lockoutUntilMs = until)
    }

    fun reset(): PinBackoffState = PinBackoffState(failedAttempts = 0, lockoutUntilMs = 0L)
}
