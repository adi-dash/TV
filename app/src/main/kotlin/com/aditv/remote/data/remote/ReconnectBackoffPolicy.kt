package com.aditv.remote.data.remote

/**
 * Bounded exponential backoff policy for automatic reconnection after unexpected drops.
 * Default sequence: 1000ms -> 2000ms -> 4000ms -> 8000ms -> 8000ms (max 5 attempts).
 */
data class ReconnectBackoffPolicy(
    val baseDelayMs: Long = 1_000L,
    val maxDelayMs: Long = 8_000L,
    val maxAttempts: Int = 5,
) {
    fun delayForAttempt(attemptIndex: Int): Long {
        if (attemptIndex < 0) return baseDelayMs
        val shift = attemptIndex.coerceAtMost(20)
        val raw = baseDelayMs shl shift
        return if (raw <= 0L) maxDelayMs else raw.coerceAtMost(maxDelayMs)
    }

    fun canRetry(attemptIndex: Int): Boolean = attemptIndex in 0 until maxAttempts
}

/**
 * Stateful attempt tracker for exponential-backoff retries, resetting cleanly on
 * successful [com.aditv.remote.data.model.ConnectionState.Connected] or manual reconnect.
 */
class ReconnectBackoffTracker(
    private val policy: ReconnectBackoffPolicy = ReconnectBackoffPolicy(),
) {
    var attemptCount: Int = 0
        private set

    fun nextDelayOrNull(): Long? {
        if (!policy.canRetry(attemptCount)) return null
        val delay = policy.delayForAttempt(attemptCount)
        attemptCount++
        return delay
    }

    fun reset() {
        attemptCount = 0
    }
}
