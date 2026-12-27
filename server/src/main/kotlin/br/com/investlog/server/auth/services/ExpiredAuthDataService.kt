package br.com.investlog.server.auth.services

import br.com.investlog.server.auth.repositories.PasswordRecoveryAttemptRepository
import br.com.investlog.server.auth.repositories.TrustedDeviceRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.OffsetDateTime

private val logger = KotlinLogging.logger {}

@Service
@Transactional(readOnly = true)
class ExpiredAuthDataService(
    private val trustedDeviceRepository: TrustedDeviceRepository,
    private val passwordRecoveryAttemptRepository: PasswordRecoveryAttemptRepository,
    private val clock: Clock,
) {

    @Transactional
    fun deleteExpired() {
        val now = OffsetDateTime.now(clock)
        val devices = trustedDeviceRepository.deleteExpiredBy(now)
        val attempts = passwordRecoveryAttemptRepository.deleteExpiredBy(now)
        logger.info { "Removed $devices expired trusted devices and $attempts expired password recovery attempts" }
    }
}
