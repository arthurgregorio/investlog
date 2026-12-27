package br.com.investlog.server.shared.security

import br.com.investlog.server.auth.security.AttemptKeys
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AttemptLockoutTrackerTest {

    private val clock = MutableClock(Instant.parse("2026-01-01T00:00:00Z"))

    private fun trackerWith(failureWindow: Duration?) = AttemptLockoutTracker(
        maxAttempts = 3,
        baseDuration = Duration.ofMinutes(1),
        clock = clock,
        failureWindow = failureWindow,
    )

    @Test
    fun `failures below the threshold do not lock and the one that reaches it does`() {
        val tracker = trackerWith(failureWindow = null)

        repeat(2) { tracker.recordFailure("someone@example.com") }
        assertNull(tracker.lockedUntil("someone@example.com"))

        tracker.recordFailure("someone@example.com")

        assertNotNull(tracker.lockedUntil("someone@example.com"))
        assertNull(tracker.lockedUntil("other@example.com"))
    }

    @Test
    fun `a key unlocks once the lockout elapses`() {
        val tracker = trackerWith(failureWindow = null)

        repeat(3) { tracker.recordFailure("someone@example.com") }
        clock.advance(Duration.ofMinutes(1))

        assertNull(tracker.lockedUntil("someone@example.com"))
    }

    @Test
    fun `a success clears the failure count and any lockout`() {
        val tracker = trackerWith(failureWindow = null)

        repeat(2) { tracker.recordFailure("someone@example.com") }
        tracker.recordSuccess("someone@example.com")
        repeat(2) { tracker.recordFailure("someone@example.com") }
        assertNull(tracker.lockedUntil("someone@example.com"))

        tracker.recordFailure("someone@example.com")
        tracker.recordSuccess("someone@example.com")

        assertNull(tracker.lockedUntil("someone@example.com"))
    }

    @Test
    fun `repeated lockouts back off exponentially`() {
        val tracker = trackerWith(failureWindow = null)

        repeat(3) { tracker.recordFailure("someone@example.com") }
        assertEquals(clock.instant().plus(Duration.ofMinutes(1)), tracker.lockedUntil("someone@example.com"))
        clock.advance(Duration.ofMinutes(1))

        repeat(3) { tracker.recordFailure("someone@example.com") }

        assertEquals(clock.instant().plus(Duration.ofMinutes(2)), tracker.lockedUntil("someone@example.com"))
    }

    @Test
    fun `clearing an account clears its keys whatever the case the e-mail was typed or stored in`() {
        val tracker = trackerWith(failureWindow = null)
        val attemptKey = AttemptKeys.of(" Someone@Example.com", "203.0.113.1")
        repeat(3) { tracker.recordFailure(attemptKey) }

        tracker.clearKeysStartingWith(AttemptKeys.prefixOf("SomeOne@example.com"))

        assertNull(tracker.lockedUntil(attemptKey))
    }

    @Test
    fun `failures older than the window stop counting toward a lockout`() {
        val tracker = trackerWith(failureWindow = Duration.ofMinutes(10))

        repeat(2) { tracker.recordFailure("203.0.113.9") }
        clock.advance(Duration.ofMinutes(11))
        tracker.recordFailure("203.0.113.9")

        assertNull(tracker.lockedUntil("203.0.113.9"))
    }

    @Test
    fun `failures inside the window still add up to a lockout`() {
        val tracker = trackerWith(failureWindow = Duration.ofMinutes(10))

        tracker.recordFailure("203.0.113.9")
        clock.advance(Duration.ofMinutes(9))
        tracker.recordFailure("203.0.113.9")
        clock.advance(Duration.ofMinutes(9))
        tracker.recordFailure("203.0.113.9")

        assertNotNull(tracker.lockedUntil("203.0.113.9"))
    }

    @Test
    fun `without a window failures add up for twice the longest lockout`() {
        val tracker = trackerWith(failureWindow = null)

        repeat(2) { tracker.recordFailure("someone@example.com|203.0.113.9") }
        clock.advance(Duration.ofMinutes(63))
        tracker.recordFailure("someone@example.com|203.0.113.9")

        assertNotNull(tracker.lockedUntil("someone@example.com|203.0.113.9"))
    }

    @Test
    fun `a key that stays quiet is forgotten`() {
        val tracker = trackerWith(failureWindow = null)

        repeat(2) { tracker.recordFailure("someone@example.com|203.0.113.9") }
        clock.advance(Duration.ofMinutes(65))
        tracker.recordFailure("someone@example.com|203.0.113.9")

        assertNull(tracker.lockedUntil("someone@example.com|203.0.113.9"))
    }

    @Test
    fun `the number of remembered keys has a maximum`() {
        val tracker = AttemptLockoutTracker(
            maxAttempts = 1,
            baseDuration = Duration.ofMinutes(1),
            clock = clock,
            maximumEntries = 2,
        )
        val keys = (1..50).map { number -> "attempt$number@example.com|203.0.113.9" }

        keys.forEach(tracker::recordFailure)

        assertEquals(2, keys.count { key -> tracker.lockedUntil(key) != null })
    }

    @Test
    fun `clearing by prefix removes every key of that account and no other`() {
        val tracker = trackerWith(failureWindow = null)
        val keys = listOf("someone@example.com|203.0.113.9", "someone@example.com|198.51.100.4", "other@example.com|203.0.113.9")
        keys.forEach { key -> repeat(3) { tracker.recordFailure(key) } }

        tracker.clearKeysStartingWith("someone@example.com|")

        assertNull(tracker.lockedUntil(keys[0]))
        assertNull(tracker.lockedUntil(keys[1]))
        assertNotNull(tracker.lockedUntil(keys[2]))
    }

    @Test
    fun `a lockout keeps its escalating backoff when a window is configured`() {
        val tracker = trackerWith(failureWindow = Duration.ofMinutes(10))

        repeat(3) { tracker.recordFailure("203.0.113.9") }
        assertEquals(clock.instant().plus(Duration.ofMinutes(1)), tracker.lockedUntil("203.0.113.9"))

        clock.advance(Duration.ofMinutes(1))
        repeat(3) { tracker.recordFailure("203.0.113.9") }

        assertEquals(clock.instant().plus(Duration.ofMinutes(2)), tracker.lockedUntil("203.0.113.9"))
    }
}
