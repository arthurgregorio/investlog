package br.com.investlog.server.mail

import br.com.investlog.server.IsolatedIntegrationTest
import br.com.investlog.server.expectDetail
import br.com.investlog.server.expectErrors
import br.com.investlog.server.htmlOf
import br.com.investlog.server.jooq.system.tables.references.MAIL_SETTINGS
import br.com.investlog.server.jooq.system.tables.references.USERS
import br.com.investlog.server.mail.services.MailPasswordCipher
import br.com.investlog.server.registerApproveAndLogin
import br.com.investlog.server.shared.security.AdminAccount
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.GreenMailUtil
import com.icegreen.greenmail.util.ServerSetupTest
import jakarta.mail.internet.MimeMultipart
import org.jooq.DSLContext
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@TestPropertySource(properties = ["investlog.mail.encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="])
class MailSettingsControllerTest : IsolatedIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var mailPasswordCipher: MailPasswordCipher

    @BeforeEach
    fun prepareMail() {
        greenMail.purgeEmailFromAllMailboxes()
    }

    @Test
    fun `starts disabled and not configured`() {
        restTestClient.get()
            .uri(SETTINGS_URI)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.enabled").isEqualTo(false)
            .jsonPath("$.configured").isEqualTo(false)
            .jsonPath("$.passwordSet").isEqualTo(false)
            .jsonPath("$.security").isEqualTo("STARTTLS")
            .jsonPath("$.host").doesNotExist()
    }

    @Test
    fun `refuses to enable sending before the server is saved`() {
        restTestClient.patch()
            .uri("$SETTINGS_URI/enabled")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"enabled":true}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Salve o servidor SMTP antes de ativar o envio")
    }

    @Test
    fun `refuses a test send before the server is saved`() {
        restTestClient.post()
            .uri("$SETTINGS_URI/test")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"recipient":"destino@example.com"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Salve o servidor SMTP antes de enviar um teste")
    }

    @Test
    fun `rejects settings without the required fields`() {
        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"host":" ","port":0,"security":"NONE","fromAddress":"not-an-email","publicUrl":"ftp://investlog.example.com"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.errors.length()").isEqualTo(4)
            .jsonPath("$.errors[?(@ == 'O servidor é obrigatório')]").exists()
            .jsonPath("$.errors[?(@ == 'A porta deve estar entre 1 e 65535')]").exists()
            .jsonPath("$.errors[?(@ == 'O e-mail do remetente deve ser um e-mail válido')]").exists()
            .jsonPath("$.errors[?(@ == 'A URL pública deve começar com http:// ou https://')]").exists()
    }

    @Test
    fun `an empty field is reported once, by the name the screen shows`() {
        listOf("", "   ").forEach { publicUrl ->
            restTestClient.put()
                .uri(SETTINGS_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .body(settingsBody(publicUrl = publicUrl))
                .exchange()
                .expectStatus().isBadRequest()
                .expectErrors("A URL pública é obrigatória")
        }

        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"host":"","port":25,"security":"NONE","fromAddress":"","publicUrl":"https://investlog.example.com"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.errors.length()").isEqualTo(2)
            .jsonPath("$.errors[?(@ == 'O servidor é obrigatório')]").exists()
            .jsonPath("$.errors[?(@ == 'O e-mail do remetente é obrigatório')]").exists()
    }

    @Test
    fun `asks for the port when it is empty, missing or not a number`() {
        val withoutPort = """{"host":"localhost","security":"NONE","fromAddress":"investlog@example.com","publicUrl":"https://investlog.example.com"}"""

        listOf(settingsBody(port = null), withoutPort).forEach { body ->
            restTestClient.put()
                .uri(SETTINGS_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .exchange()
                .expectStatus().isBadRequest()
                .expectErrors("A porta deve ser um número entre 1 e 65535")
        }

        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"host":"","port":null,"security":"NONE","fromAddress":"investlog@example.com","publicUrl":"https://investlog.example.com"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.errors.length()").isEqualTo(2)
            .jsonPath("$.errors[?(@ == 'O servidor é obrigatório')]").exists()
            .jsonPath("$.errors[?(@ == 'A porta deve ser um número entre 1 e 65535')]").exists()
    }

    @Test
    fun `rejects a port above the valid range and an unknown security mode`() {
        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(settingsBody(port = 65536))
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("A porta deve estar entre 1 e 65535")

        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(settingsBody(security = "TLS"))
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Failed to read request")
    }

    @Test
    fun `saves the server and stores the password encrypted`() {
        val body = restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(settingsBody(password = SMTP_PASSWORD, publicUrl = "https://investlog.example.com/"))
            .exchange()
            .expectStatus().isOk()
            .returnResult<String>()
            .responseBody

        assertNotNull(body)
        assertFalse(body.contains(SMTP_PASSWORD))
        assertFalse(body.contains("ciphertext", ignoreCase = true))

        restTestClient.get()
            .uri(SETTINGS_URI)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.enabled").isEqualTo(false)
            .jsonPath("$.configured").isEqualTo(true)
            .jsonPath("$.host").isEqualTo("localhost")
            .jsonPath("$.port").isEqualTo(greenMail.smtp.port)
            .jsonPath("$.security").isEqualTo("NONE")
            .jsonPath("$.username").isEqualTo(SMTP_USERNAME)
            .jsonPath("$.passwordSet").isEqualTo(true)
            .jsonPath("$.password").doesNotExist()
            .jsonPath("$.passwordCiphertext").doesNotExist()
            .jsonPath("$.fromAddress").isEqualTo("investlog@example.com")
            .jsonPath("$.fromName").isEqualTo("InvestLog")
            .jsonPath("$.publicUrl").isEqualTo("https://investlog.example.com")

        val storedCiphertext = storedPasswordCiphertext()

        assertNotNull(storedCiphertext)
        assertNotEquals(SMTP_PASSWORD, storedCiphertext)
        assertFalse(storedCiphertext.contains(SMTP_PASSWORD))
        assertEquals(SMTP_PASSWORD, mailPasswordCipher.decrypt(storedCiphertext))
    }

    @Test
    fun `saving with a blank password keeps the stored one`() {
        saveServerWithPassword()

        val ciphertextBefore = storedPasswordCiphertext()

        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(settingsBody(password = "  ", fromName = "Equipe InvestLog"))
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.configured").isEqualTo(true)
            .jsonPath("$.username").isEqualTo(SMTP_USERNAME)
            .jsonPath("$.passwordSet").isEqualTo(true)
            .jsonPath("$.fromName").isEqualTo("Equipe InvestLog")

        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(settingsBody(password = null))
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.passwordSet").isEqualTo(true)

        assertEquals(ciphertextBefore, storedPasswordCiphertext())
    }

    @Test
    fun `sends the test email to the typed recipient`() {
        saveServerWithPassword()

        dsl.update(USERS).set(USERS.ACCENT_COLOR, "indigo").where(USERS.EMAIL.eq(AdminAccount.EMAIL)).execute()

        restTestClient.post()
            .uri("$SETTINGS_URI/test")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"recipient":"destino@example.com"}""")
            .exchange()
            .expectStatus().isNoContent()

        val message = greenMail.receivedMessages.single()
        val content = message.content as MimeMultipart
        val rawMessage = GreenMailUtil.getWholeMessage(message)

        assertEquals("Teste de envio do InvestLog", message.subject)
        assertEquals("destino@example.com", message.allRecipients.single().toString())
        assertTrue(message.from.single().toString().contains("investlog@example.com"))
        assertTrue(rawMessage.contains("text/plain"))
        assertTrue(rawMessage.contains("text/html"))
        assertTrue(content.count > 0)
        assertTrue(htmlOf(message).contains("#3950c8"))
    }

    @Test
    fun `toggles sending on and off once the server is saved`() {
        saveServerWithPassword()

        restTestClient.patch()
            .uri("$SETTINGS_URI/enabled")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"enabled":true}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.enabled").isEqualTo(true)

        restTestClient.patch()
            .uri("$SETTINGS_URI/enabled")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"enabled":false}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.enabled").isEqualTo(false)
    }

    @Test
    fun `rejects a test send to an invalid recipient`() {
        saveServerWithPassword()

        restTestClient.post()
            .uri("$SETTINGS_URI/test")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"recipient":"not-an-email"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("recipient deve ser um e-mail válido")
    }

    @Test
    fun `reports the SMTP error when the server cannot be reached`() {
        val closedPort = ServerSocket(0).use { socket -> socket.localPort }

        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(settingsBody(port = closedPort))
            .exchange()
            .expectStatus().isOk()

        restTestClient.post()
            .uri("$SETTINGS_URI/test")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"recipient":"destino@example.com"}""")
            .exchange()
            .expectStatus().isEqualTo(422)
            .expectBody()
            .jsonPath("$.detail").value<String> { detail -> assertTrue(detail.contains("connect", ignoreCase = true)) }

        assertTrue(greenMail.receivedMessages.isEmpty())
    }

    @Test
    fun `a non-admin is forbidden from every mail settings endpoint`() {
        val cookie = registerApproveAndLogin("mail-settings-user@example.com", "Senha123")

        restTestClient.get()
            .uri(SETTINGS_URI)
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isEqualTo(403)

        restTestClient.put()
            .uri(SETTINGS_URI)
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body(settingsBody())
            .exchange()
            .expectStatus().isEqualTo(403)

        restTestClient.patch()
            .uri("$SETTINGS_URI/enabled")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"enabled":true}""")
            .exchange()
            .expectStatus().isEqualTo(403)

        restTestClient.post()
            .uri("$SETTINGS_URI/test")
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"recipient":"destino@example.com"}""")
            .exchange()
            .expectStatus().isEqualTo(403)
    }

    private fun saveServerWithPassword() {
        restTestClient.put()
            .uri(SETTINGS_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(settingsBody(password = SMTP_PASSWORD))
            .exchange()
            .expectStatus().isOk()
    }

    private fun storedPasswordCiphertext(): String? =
        dsl.select(MAIL_SETTINGS.PASSWORD_CIPHERTEXT).from(MAIL_SETTINGS).fetchSingle().value1()

    private fun settingsBody(
        port: Int? = greenMail.smtp.port,
        security: String = "NONE",
        password: String? = null,
        fromName: String = "InvestLog",
        publicUrl: String = "https://investlog.example.com",
    ): String {
        val passwordField = password?.let { """"password":"$it",""" } ?: ""

        return """{"host":"localhost","port":$port,"security":"$security","username":"$SMTP_USERNAME",$passwordField"fromAddress":"investlog@example.com","fromName":"$fromName","publicUrl":"$publicUrl"}"""
    }

    companion object {
        private const val SETTINGS_URI = "/private/v1/mail-settings"
        private const val SMTP_USERNAME = "smtp-user"
        private const val SMTP_PASSWORD = "segredo-do-smtp"

        private val greenMail = GreenMail(ServerSetupTest.SMTP.dynamicPort()).apply {
            setUser(SMTP_USERNAME, SMTP_PASSWORD)
            start()
        }

        @JvmStatic
        @AfterAll
        fun stopGreenMail() {
            greenMail.stop()
        }
    }
}
