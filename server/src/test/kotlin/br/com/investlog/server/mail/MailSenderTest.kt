package br.com.investlog.server.mail

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.SharedStateReset
import br.com.investlog.server.mail.repositories.MailServerUpdate
import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.rest.payloads.MailSecurity
import br.com.investlog.server.mail.services.MailMessage
import br.com.investlog.server.mail.services.MailRequested
import br.com.investlog.server.mail.services.MailSendOutcome
import br.com.investlog.server.mail.services.MailSender
import br.com.investlog.server.profile.rest.payloads.AccentColor
import br.com.investlog.server.shared.exceptions.MailDeliveryException
import br.com.investlog.server.textPartsOf
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetupTest
import jakarta.mail.internet.MimeMessage
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Order
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.context.ApplicationEventPublisher
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.http.MediaType
import org.springframework.mail.MailSendException
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.transaction.support.TransactionTemplate
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MailSenderTest : BaseIntegrationTest() {

    @Autowired
    lateinit var mailSender: MailSender

    @Autowired
    lateinit var mailSettingsRepository: MailSettingsRepository

    @Autowired
    lateinit var applicationEventPublisher: ApplicationEventPublisher

    @Autowired
    lateinit var transactionTemplate: TransactionTemplate

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var applicationContext: ApplicationContext

    @BeforeEach
    fun resetSharedStateAndMail() {
        SharedStateReset(applicationContext as ConfigurableApplicationContext).reset()
        greenMail.purgeEmailFromAllMailboxes()
    }

    @Test
    @Order(1)
    fun `sends nothing while the settings are incomplete, even when enabled`() {
        mailSettingsRepository.updateEnabled(true)

        assertEquals(MailSendOutcome.SKIPPED, mailSender.send(testMessage()))

        assertFalse(mailSettingsRepository.isConfiguredAndEnabled())
        assertTrue(greenMail.receivedMessages.isEmpty())
    }

    @Test
    @Order(2)
    fun `sends nothing while sending is disabled`() {
        mailSettingsRepository.updateServer(serverUpdate())
        mailSettingsRepository.updateEnabled(false)

        mailSender.send(testMessage())

        assertFalse(mailSettingsRepository.isConfiguredAndEnabled())
        assertTrue(greenMail.receivedMessages.isEmpty())
    }

    @Test
    @Order(3)
    fun `sends HTML with a plain-text alternative rendered from the shared layout`() {
        enableSendingThroughGreenMail()

        mailSender.send(testMessage(to = listOf("primeiro@example.com", "segundo@example.com")))

        assertTrue(mailSettingsRepository.isConfiguredAndEnabled())
        assertEquals(2, greenMail.receivedMessages.size)

        val message = greenMail.receivedMessages.first()
        val (plainText, html) = partsOf(message)

        assertEquals("Teste do remetente", message.subject)
        assertEquals(listOf("primeiro@example.com", "segundo@example.com"), message.allRecipients.map { it.toString() })
        assertTrue(message.from.single().toString().contains("InvestLog"))
        assertTrue(html.contains("<title>Teste do remetente</title>"))
        assertTrue(html.contains("href=\"https://investlog.example.com\""))
        assertTrue(html.contains("#206bc4"))
        assertTrue(plainText.contains("O envio de e-mails está funcionando"))
        assertTrue(plainText.contains("Abrir o InvestLog: https://investlog.example.com"))
        assertTrue(plainText.contains("Você recebeu este e-mail porque um administrador do InvestLog enviou um teste para este endereço."))
        assertFalse(plainText.contains("<"))
    }

    @Test
    @Order(4)
    fun `never decrypts a stored password while no encryption key is configured`() {
        enableSendingThroughGreenMail()

        mailSettingsRepository.updateServer(serverUpdate(username = "smtp-user", passwordCiphertext = "sem-chave-para-decifrar"))

        mailSender.send(testMessage())

        assertTrue(greenMail.receivedMessages.isEmpty())

        mailSettingsRepository.updateServer(serverUpdate())

        mailSender.send(testMessage())

        assertEquals(1, greenMail.receivedMessages.size)
    }

    @Test
    @Order(5)
    fun `an SMTP failure is logged and never reaches the caller`() {
        enableSendingThroughGreenMail()

        val closedPort = ServerSocket(0).use { socket -> socket.localPort }
        mailSettingsRepository.updateServer(serverUpdate(port = closedPort))

        assertEquals(MailSendOutcome.FAILED, mailSender.send(testMessage()))

        assertTrue(greenMail.receivedMessages.isEmpty())

        mailSettingsRepository.updateServer(serverUpdate())
    }

    @Test
    @Order(6)
    fun `a MailRequested event is sent asynchronously after the transaction commits`() {
        enableSendingThroughGreenMail()

        transactionTemplate.executeWithoutResult {
            applicationEventPublisher.publishEvent(MailRequested(testMessage()))
            assertTrue(greenMail.receivedMessages.isEmpty())
        }

        assertTrue(greenMail.waitForIncomingEmail(WAIT_MILLISECONDS, 1))
        assertEquals("Teste do remetente", greenMail.receivedMessages.single().subject)
    }

    @Test
    @Order(7)
    fun `a MailRequested event from a rolled-back transaction is never sent`() {
        enableSendingThroughGreenMail()

        transactionTemplate.executeWithoutResult { status ->
            applicationEventPublisher.publishEvent(MailRequested(testMessage()))
            status.setRollbackOnly()
        }

        applicationEventPublisher.publishEvent(MailRequested(testMessage(to = listOf("fora-de-transacao@example.com"))))

        assertTrue(greenMail.waitForIncomingEmail(WAIT_MILLISECONDS, 1))
        assertEquals(listOf("fora-de-transacao@example.com"), greenMail.receivedMessages.map { it.allRecipients.single().toString() })
    }

    @Test
    @Order(8)
    fun `refuses to save a password without an encryption key`() {
        restTestClient.put()
            .uri("/private/v1/mail-settings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"host":"localhost","port":${greenMail.smtp.port},"security":"NONE","username":"smtp-user","password":"segredo","fromAddress":"investlog@example.com","publicUrl":"https://investlog.example.com"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Defina MAIL_ENCRYPTION_KEY para salvar a senha do SMTP")

        restTestClient.put()
            .uri("/private/v1/mail-settings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"host":"localhost","port":${greenMail.smtp.port},"security":"NONE","username":null,"fromAddress":"investlog@example.com","fromName":"","publicUrl":"https://investlog.example.com"}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.username").doesNotExist()
            .jsonPath("$.fromName").doesNotExist()
    }

    @Test
    @Order(9)
    fun `the message accent colors the tile, the wordmark and the footer link`() {
        enableSendingThroughGreenMail()

        mailSender.send(testMessage().copy(accentColor = AccentColor.INDIGO))

        val html = partsOf(greenMail.receivedMessages.single()).second

        assertTrue(html.contains("background-color: #4263eb; border-radius: 8px;"))
        assertTrue(html.contains("<span style=\"color: #3950c8;\">Log</span>"))
        assertTrue(html.contains("color: #3950c8; text-decoration: underline;"))
    }

    @Test
    @Order(10)
    fun `a delivered message is reported as sent`() {
        enableSendingThroughGreenMail()

        assertEquals(MailSendOutcome.SENT, mailSender.send(testMessage()))
    }

    @Test
    @Order(11)
    fun `a connection that fails to close after the server took the message is not a failure`() {
        MailSender.transmit(senderThrowing(MailSendException("Failed to close server connection after message sending")), mimeMessage())
    }

    @Test
    @Order(12)
    fun `a message the server rejects after reading it is a failure`() {
        enableSendingThroughGreenMail()

        ScriptedSmtpServer(replyToBody = "554 5.7.1 rejected").use { smtpServer ->
            mailSettingsRepository.updateServer(serverUpdate(port = smtpServer.port))

            assertEquals(MailSendOutcome.FAILED, mailSender.send(testMessage()))
            assertEquals(1, smtpServer.receivedBodies.size)
        }

        mailSettingsRepository.updateServer(serverUpdate())
    }

    @Test
    @Order(13)
    fun `a message the server read but never answered is not sent again, and the test send still reports it`() {
        enableSendingThroughGreenMail()

        ScriptedSmtpServer(replyToBody = null).use { smtpServer ->
            mailSettingsRepository.updateServer(serverUpdate(port = smtpServer.port))

            assertEquals(MailSendOutcome.SENT, mailSender.send(testMessage()))
            assertFailsWith<MailDeliveryException> { mailSender.sendOrThrow(testMessage()) }
            assertEquals(2, smtpServer.receivedBodies.size)
        }

        mailSettingsRepository.updateServer(serverUpdate())
    }

    private fun enableSendingThroughGreenMail() {
        mailSettingsRepository.updateServer(serverUpdate())
        mailSettingsRepository.updateEnabled(true)
    }

    private fun mimeMessage(): MimeMessage = JavaMailSenderImpl().createMimeMessage()

    private fun senderThrowing(failure: MailSendException) = object : JavaMailSenderImpl() {
        override fun send(mimeMessage: MimeMessage) = throw failure
    }

    private fun partsOf(message: MimeMessage): Pair<String, String> {
        val bodyParts = textPartsOf(message)

        return bodyParts.first { !it.contains("<html") } to bodyParts.first { it.contains("<html") }
    }

    private fun testMessage(to: List<String> = listOf("primeiro@example.com")) =
        MailMessage(to = to, subject = "Teste do remetente", templateName = "test")

    private fun serverUpdate(
        port: Int = greenMail.smtp.port,
        username: String? = null,
        passwordCiphertext: String? = null,
    ) = MailServerUpdate(
        host = "localhost",
        port = port,
        security = MailSecurity.NONE,
        username = username,
        passwordCiphertext = passwordCiphertext,
        fromAddress = "investlog@example.com",
        fromName = null,
        publicUrl = "https://investlog.example.com",
    )

    companion object {
        private const val WAIT_MILLISECONDS = 10_000L

        private val greenMail = GreenMail(ServerSetupTest.SMTP.dynamicPort()).apply {
            setUser("smtp-user", "a-senha-real")
            start()
        }

        @JvmStatic
        @AfterAll
        fun stopGreenMail() {
            greenMail.stop()
        }
    }
}
