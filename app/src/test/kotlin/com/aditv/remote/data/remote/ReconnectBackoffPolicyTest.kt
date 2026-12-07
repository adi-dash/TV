package com.aditv.remote.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectBackoffPolicyTest {

    @Test
    fun delayForAttempt_followsExponentialSequenceCappedAtMax() {
        val policy = ReconnectBackoffPolicy(
            baseDelayMs = 1_000L,
            maxDelayMs = 8_000L,
            maxAttempts = 5,
        )

        assertEquals(1_000L, policy.delayForAttempt(0))
        assertEquals(2_000L, policy.delayForAttempt(1))
        assertEquals(4_000L, policy.delayForAttempt(2))
        assertEquals(8_000L, policy.delayForAttempt(3))
        assertEquals(8_000L, policy.delayForAttempt(4))
        assertEquals(8_000L, policy.delayForAttempt(10))
        assertEquals(1_000L, policy.delayForAttempt(-1))
    }

    @Test
    fun canRetry_enforcesMaxAttemptsBound() {
        val policy = ReconnectBackoffPolicy(maxAttempts = 5)
        for (attempt in 0 until 5) {
            assertTrue("Attempt $attempt should be allowed", policy.canRetry(attempt))
        }
        assertFalse(policy.canRetry(5))
        assertFalse(policy.canRetry(-1))
    }

    @Test
    fun backoffTracker_progressesCapsAt8sAndResetsOnReconnect() {
        val tracker = ReconnectBackoffTracker(
            ReconnectBackoffPolicy(baseDelayMs = 1_000L, maxDelayMs = 8_000L, maxAttempts = 5),
        )

        assertEquals(1_000L, tracker.nextDelayOrNull())
        assertEquals(2_000L, tracker.nextDelayOrNull())
        assertEquals(4_000L, tracker.nextDelayOrNull())
        assertEquals(8_000L, tracker.nextDelayOrNull())
        assertEquals(8_000L, tracker.nextDelayOrNull())
        assertEquals(null, tracker.nextDelayOrNull())
        assertEquals(5, tracker.attemptCount)

        tracker.reset()
        assertEquals(0, tracker.attemptCount)
        assertEquals(1_000L, tracker.nextDelayOrNull())
    }
}
