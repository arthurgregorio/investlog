package br.com.investlog.server.auth.security

import br.com.investlog.server.config.InvestlogConfigurations
import br.com.investlog.server.lockoutConfigurations
import br.com.investlog.server.shared.exceptions.TooManyTotpAttemptsException
import br.com.investlog.server.shared.security.MutableClock
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertFailsWith

class TotpAttemptLimiterTest {

    private val clock = MutableClock(Instant.parse("2026-01-01T00:00:00Z"))

    private fun limiterWith(maxAttemptsBeforeLockout: Int, baseLockoutDuration: Duration): TotpAttemptLimiter =
        TotpAttemptLimiter(
            lockoutConfigurations(
                totp = InvestlogConfigurations.Security.Totp(true, maxAttemptsBeforeLockout, baseLockoutDuration),
                login = InvestlogConfigurations.Security.Login(5, Duration.ofMinutes(1)),
            ),
            clock,
        )

    @Test
    fun `locks after the configured attempts for the configured time until a success or a cleared account`() {
        val limiter = limiterWith(maxAttemptsBeforeLockout = 3, baseLockoutDuration = Duration.ofMinutes(2))
        val attemptKey = AttemptKeys.of("someone@example.com", "203.0.113.1")

        repeat(2) { limiter.recordFailure(attemptKey) }
        limiter.checkNotLocked(attemptKey)
        limiter.recordFailure(attemptKey)
        assertFailsWith<TooManyTotpAttemptsException> { limiter.checkNotLocked(attemptKey) }
        clock.advance(Duration.ofMinutes(2))
        limiter.checkNotLocked(attemptKey)

        repeat(3) { limiter.recordFailure(attemptKey) }
        limiter.recordSuccess(attemptKey)
        limiter.checkNotLocked(attemptKey)

        repeat(3) { limiter.recordFailure(attemptKey) }
        limiter.clearAllFor("SomeOne@example.com")
        limiter.checkNotLocked(attemptKey)
    }
}
