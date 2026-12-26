package br.com.investlog.server.mail.services

import br.com.investlog.server.mail.repositories.MailSettings
import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.rest.payloads.MailSecurity
import br.com.investlog.server.shared.exceptions.InvalidMailSettingsException
import br.com.investlog.server.shared.exceptions.MailDeliveryException
import br.com.investlog.server.shared.security.DemoModeGuard
import br.com.investlog.server.shared.utils.sanitizedForLog
import io.github.oshai.kotlinlogging.KotlinLogging
import org.eclipse.angus.mail.smtp.SMTPSendFailedException
import jakarta.mail.MessagingException
import jakarta.mail.Session
import jakarta.mail.internet.MimeMessage
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.mail.MailSendException
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.springframework.mail.javamail.MimeMessageHelper
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import org.thymeleaf.TemplateEngine
import org.thymeleaf.context.Context
import java.io.OutputStream
import java.util.Locale
import java.util.Properties

private val logger = KotlinLogging.logger {}

@Component
class MailSender(
    private val mailSettingsRepository: MailSettingsRepository,
    private val mailPasswordCipher: MailPasswordCipher,
    private val demoModeGuard: DemoModeGuard,
    @Qualifier("mailTemplateEngine")
    private val mailTemplateEngine: TemplateEngine,
    private val transactionTemplate: TransactionTemplate,
) {

    fun send(message: MailMessage): MailSendOutcome =
        try {
            val settings = settings()

            when {
                demoModeGuard.isDemoMode() -> skip(message, "Demo mode is on")
                !settings.enabled -> skip(message, "Email sending is disabled")
                !settings.isConfigured() -> skip(message, "SMTP settings are incomplete")
                else -> {
                    deliver(settings, message)
                    MailSendOutcome.SENT
                }
            }
        } catch (exception: Exception) {
            val description = "\"${message.subject.sanitizedForLog()}\" to ${message.to.map { it.sanitizedForLog() }}"

            if (exception.cause is UnconfirmedDeliveryException) {
                logger.warn(exception) { "The SMTP server did not confirm $description after receiving it, not sending it again" }
                MailSendOutcome.SENT
            } else {
                logger.warn(exception) { "Could not send $description" }
                MailSendOutcome.FAILED
            }
        }

    fun sendOrThrow(message: MailMessage) {
        demoModeGuard.assertNotDemoMode()

        val settings = settings()

        if (!settings.isConfigured()) {
            throw InvalidMailSettingsException("Salve o servidor SMTP antes de enviar um teste")
        }

        deliver(settings, message)
    }

    // A query outside a transaction keeps its pooled connection bound until a NOT_SUPPORTED caller returns, SMTP included.
    private fun settings(): MailSettings = transactionTemplate.execute { mailSettingsRepository.find() }

    private fun skip(message: MailMessage, reason: String): MailSendOutcome {
        logger.info { "$reason, not sending \"${message.subject.sanitizedForLog()}\"" }
        return MailSendOutcome.SKIPPED
    }

    private fun deliver(settings: MailSettings, message: MailMessage) {
        try {
            val javaMailSender = javaMailSenderFor(settings, passwordOf(settings))
            val html = render(settings, message)

            val mimeMessage = TrackedMimeMessage(javaMailSender.session)

            MimeMessageHelper(mimeMessage, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, ENCODING).apply {
                setFrom(settings.fromAddress!!, settings.fromName ?: DEFAULT_FROM_NAME)
                setTo(message.to.toTypedArray())
                setSubject(message.subject)
                setText(MailPlainText.from(html), html)
            }

            transmit(javaMailSender, mimeMessage)
        } catch (exception: Exception) {
            throw MailDeliveryException(describe(exception), exception)
        }
    }

    private fun passwordOf(settings: MailSettings): String? =
        settings.passwordCiphertext
            ?.takeIf { settings.username != null && mailPasswordCipher.isAvailable() }
            ?.let(mailPasswordCipher::decrypt)

    private fun render(settings: MailSettings, message: MailMessage): String {
        val context = Context(PORTUGUESE_BRAZIL).apply {
            setVariables(message.variables)
            setVariable("subject", message.subject)
            setVariable("publicUrl", settings.publicUrl)
            setVariable("theme", MailTheme.of(message.accentColor))
        }

        return mailTemplateEngine.process(message.templateName, context)
    }

    companion object {
        private const val ENCODING = "UTF-8"
        private const val DEFAULT_FROM_NAME = "InvestLog"
        private const val TIMEOUT_MILLISECONDS = "15000"
        private val PORTUGUESE_BRAZIL: Locale = Locale.forLanguageTag("pt-BR")
        private val REJECTION_REPLY_CODES = 400..599

        fun transmit(javaMailSender: JavaMailSender, mimeMessage: MimeMessage) {
            try {
                javaMailSender.send(mimeMessage)
            } catch (exception: MailSendException) {
                // Spring reports no failed message only when closing the connection fails after the server accepted it.
                if (exception.failedMessages.isEmpty()) {
                    logger.warn(exception) { "The SMTP connection did not close cleanly after the message was accepted" }
                    return
                }

                val handedOver = (mimeMessage as? TrackedMimeMessage)?.bodyWritten == true
                if (handedOver && !isRejection(exception)) throw UnconfirmedDeliveryException(exception)

                throw exception
            }
        }

        private fun isRejection(exception: MailSendException): Boolean =
            exception.failedMessages.values.any { failure ->
                (failure as? SMTPSendFailedException)?.returnCode in REJECTION_REPLY_CODES
            }

        fun javaMailSenderFor(settings: MailSettings, password: String?): JavaMailSenderImpl =
            JavaMailSenderImpl().apply {
                host = settings.host
                port = settings.port!!
                username = settings.username
                this.password = password
                defaultEncoding = ENCODING
                javaMailProperties = smtpPropertiesFor(settings)
            }

        fun smtpPropertiesFor(settings: MailSettings): Properties = Properties().apply {
            setProperty("mail.smtp.auth", (settings.username != null).toString())
            setProperty("mail.smtp.connectiontimeout", TIMEOUT_MILLISECONDS)
            setProperty("mail.smtp.timeout", TIMEOUT_MILLISECONDS)
            setProperty("mail.smtp.writetimeout", TIMEOUT_MILLISECONDS)
            setProperty("mail.smtp.starttls.enable", (settings.security == MailSecurity.STARTTLS).toString())
            setProperty("mail.smtp.starttls.required", (settings.security == MailSecurity.STARTTLS).toString())
            setProperty("mail.smtp.ssl.enable", (settings.security == MailSecurity.SSL_TLS).toString())
        }

        fun describe(exception: Throwable): String {
            val causes = generateSequence(exception) { it.cause }.toList()
            val messagingException = causes.firstOrNull { it is MessagingException && !it.message.isNullOrBlank() }

            return messagingException?.message
                ?: causes.lastOrNull { !it.message.isNullOrBlank() }?.message
                ?: exception.javaClass.simpleName
        }
    }
}

private class TrackedMimeMessage(session: Session) : MimeMessage(session) {

    var bodyWritten = false
        private set

    override fun writeTo(os: OutputStream, ignoreList: Array<out String>?) {
        super.writeTo(os, ignoreList)
        bodyWritten = true
    }
}

class UnconfirmedDeliveryException(cause: Throwable) : RuntimeException(cause.message, cause)
