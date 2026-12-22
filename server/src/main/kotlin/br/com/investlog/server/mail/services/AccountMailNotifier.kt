package br.com.investlog.server.mail.services

import br.com.investlog.server.profile.rest.payloads.AccentColor
import br.com.investlog.server.shared.security.AuthProvider
import br.com.investlog.server.shared.security.CurrentUser
import br.com.investlog.server.shared.security.UserRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.web.util.UriUtils
import java.time.Clock
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val logger = KotlinLogging.logger {}

@Component
class AccountMailNotifier(
    private val userRepository: UserRepository,
    private val applicationEventPublisher: ApplicationEventPublisher,
    private val clock: Clock,
) {

    fun notifyPendingApproval(user: CurrentUser) {
        val administrators = userRepository.findAdministratorsToNotify()

        if (administrators.isEmpty()) {
            logger.info { "No approved administrator to notify about a new user awaiting approval" }
            return
        }

        val createdAt = currentDateTime()

        administrators.forEach { administrator ->
            publish(
                MailMessage(
                    to = listOf(administrator.email),
                    subject = "$PENDING_APPROVAL_SUBJECT: ${user.name}",
                    templateName = PENDING_APPROVAL_TEMPLATE,
                    variables = mapOf(
                        "recipientName" to administrator.name,
                        "userName" to user.name,
                        "userEmail" to user.email,
                        "signUpMethod" to signUpMethodOf(user.authProvider),
                        "createdAt" to createdAt,
                    ),
                    accentColor = administrator.accentColor,
                )
            )
        }
    }

    fun notifyAccountApproved(name: String, email: String, accentColor: AccentColor) {
        publish(
            MailMessage(
                to = listOf(email),
                subject = ACCOUNT_APPROVED_SUBJECT,
                templateName = ACCOUNT_APPROVED_TEMPLATE,
                variables = mapOf(
                    "userName" to name,
                    "userEmail" to email,
                ),
                accentColor = accentColor,
            )
        )
    }

    fun notifyPasswordRecovery(user: CurrentUser, token: String) {
        publish(
            MailMessage(
                to = listOf(user.email),
                subject = PASSWORD_RECOVERY_SUBJECT,
                templateName = PASSWORD_RECOVERY_TEMPLATE,
                variables = mapOf(
                    "userName" to user.name,
                    "recoveryPath" to "/recover-password#token=${encoded(token)}&email=${encoded(user.email)}",
                ),
                accentColor = user.accentColor,
            )
        )
    }

    fun notifyPasswordChanged(user: CurrentUser) {
        publish(
            MailMessage(
                to = listOf(user.email),
                subject = PASSWORD_CHANGED_SUBJECT,
                templateName = PASSWORD_CHANGED_TEMPLATE,
                variables = mapOf(
                    "userName" to user.name,
                    "changedAt" to currentDateTime(),
                    "changeMethod" to "Recuperação de senha",
                ),
                accentColor = user.accentColor,
            )
        )
    }

    private fun currentDateTime(): String = DATE_TIME_FORMATTER.format(clock.instant().atZone(SAO_PAULO))

    private fun encoded(value: String): String = UriUtils.encode(value, Charsets.UTF_8)

    private fun publish(message: MailMessage) {
        applicationEventPublisher.publishEvent(MailRequested(message))
    }

    private fun signUpMethodOf(authProvider: AuthProvider): String =
        when (authProvider) {
            AuthProvider.LOCAL -> "E-mail e senha"
            AuthProvider.GOOGLE -> "Conta Google"
        }

    companion object {
        private const val PENDING_APPROVAL_SUBJECT = "Novo usuário aguardando aprovação"
        private const val PENDING_APPROVAL_TEMPLATE = "user-pending-approval"
        private const val ACCOUNT_APPROVED_SUBJECT = "Sua conta no InvestLog foi aprovada"
        private const val ACCOUNT_APPROVED_TEMPLATE = "account-approved"
        private const val PASSWORD_RECOVERY_SUBJECT = "Redefina sua senha do InvestLog"
        private const val PASSWORD_RECOVERY_TEMPLATE = "password-recovery"
        private const val PASSWORD_CHANGED_SUBJECT = "Sua senha do InvestLog foi alterada"
        private const val PASSWORD_CHANGED_TEMPLATE = "password-changed"
        private val SAO_PAULO: ZoneId = ZoneId.of("America/Sao_Paulo")
        private val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")
    }
}
