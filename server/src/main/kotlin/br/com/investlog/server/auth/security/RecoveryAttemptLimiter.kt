package br.com.investlog.server.auth.security

import br.com.investlog.server.config.InvestlogConfigurations
import br.com.investlog.server.shared.exceptions.TooManyRecoveryAttemptsException
import br.com.investlog.server.shared.security.AttemptLockoutTracker
import org.springframework.stereotype.Component
import java.time.Clock

@Component
class RecoveryAttemptLimiter(investlogConfigurations: InvestlogConfigurations, clock: Clock) {

    private val tracker = AttemptLockoutTracker(
        maxAttempts = investlogConfigurations.security.recoveryLimit.maxAttempts,
        baseDuration = investlogConfigurations.security.recoveryLimit.baseDuration,
        clock = clock,
        failureWindow = investlogConfigurations.security.recoveryLimit.failureWindow,
    )

    fun checkAndRecord(clientIp: String) {
        if (tracker.lockedUntil(clientIp) != null) {
            throw TooManyRecoveryAttemptsException("Muitos pedidos de recuperação de senha, tente novamente mais tarde")
        }
        tracker.recordFailure(clientIp)
    }
}
