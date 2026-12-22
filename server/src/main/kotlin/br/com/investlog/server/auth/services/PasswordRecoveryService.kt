package br.com.investlog.server.auth.services

import br.com.investlog.server.auth.repositories.PasswordRecoveryAttemptRepository
import br.com.investlog.server.auth.rest.payloads.ForgotPasswordRequest
import br.com.investlog.server.auth.rest.payloads.RecoverPasswordRequest
import br.com.investlog.server.auth.security.ClientIpResolver
import br.com.investlog.server.auth.security.LoginAttemptLimiter
import br.com.investlog.server.auth.security.RecoveryAttemptLimiter
import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.services.AccountMailNotifier
import br.com.investlog.server.shared.exceptions.InvalidRecoveryTokenException
import br.com.investlog.server.shared.security.AdminAccount
import br.com.investlog.server.shared.security.AuthProvider
import br.com.investlog.server.shared.security.CurrentUser
import br.com.investlog.server.shared.security.DemoModeGuard
import br.com.investlog.server.shared.security.SecureTokens
import br.com.investlog.server.shared.security.UserRepository
import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.OffsetDateTime

@Service
@Transactional(readOnly = true)
class PasswordRecoveryService(
    private val passwordRecoveryAttemptRepository: PasswordRecoveryAttemptRepository,
    private val userRepository: UserRepository,
    private val mailSettingsRepository: MailSettingsRepository,
    private val recoveryAttemptLimiter: RecoveryAttemptLimiter,
    private val loginAttemptLimiter: LoginAttemptLimiter,
    private val clientIpResolver: ClientIpResolver,
    private val accountMailNotifier: AccountMailNotifier,
    private val passwordEncoder: PasswordEncoder,
    private val demoModeGuard: DemoModeGuard,
    private val clock: Clock,
) {

    fun isAvailable(): Boolean = !demoModeGuard.isDemoMode() && mailSettingsRepository.isConfiguredAndEnabled()

    @Transactional
    fun requestRecovery(request: ForgotPasswordRequest, servletRequest: HttpServletRequest) {

        recoveryAttemptLimiter.checkAndRecord(clientIpResolver.resolve(servletRequest))

        if (!isAvailable()) return

        val user = lockRecoverableUser(request.email) ?: return
        val now = OffsetDateTime.now(clock)

        if (passwordRecoveryAttemptRepository.existsUsableCreatedAfter(user.id, now.minus(REQUEST_INTERVAL), now)) return

        val token = SecureTokens.generate()

        passwordRecoveryAttemptRepository.create(
            userId = user.id,
            tokenHash = SecureTokens.hashOf(token),
            createdAt = now,
            expiresAt = now.plus(TOKEN_VALIDITY),
        )

        accountMailNotifier.notifyPasswordRecovery(user, token)
    }

    @Transactional
    fun recover(request: RecoverPasswordRequest) {

        val user = lockRecoverableUser(request.email) ?: throw invalidToken()

        if (!passwordRecoveryAttemptRepository.markAsUsed(user.id, SecureTokens.hashOf(request.token), OffsetDateTime.now(clock))) {
            throw invalidToken()
        }

        passwordRecoveryAttemptRepository.cancelUnusedOf(user.id)
        userRepository.updatePasswordHash(user.id, passwordEncoder.encode(request.password)!!)
        loginAttemptLimiter.clearAllFor(user.email)
        accountMailNotifier.notifyPasswordChanged(user)
    }

    private fun lockRecoverableUser(email: String): CurrentUser? =
        userRepository.findByEmailIgnoringCaseForUpdate(email)
            ?.takeIf { user -> user.authProvider == AuthProvider.LOCAL && user.email != AdminAccount.EMAIL }

    private fun invalidToken() = InvalidRecoveryTokenException("Este link de recuperação é inválido ou expirou")

    companion object {
        private val TOKEN_VALIDITY: Duration = Duration.ofHours(3)
        private val REQUEST_INTERVAL: Duration = Duration.ofMinutes(5)
    }
}
