package br.com.investlog.server.auth.rest

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.system.tables.references.PASSWORD_RECOVERY_ATTEMPTS
import br.com.investlog.server.mail.repositories.MailServerUpdate
import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.rest.payloads.MailSecurity
import br.com.investlog.server.shared.security.UserRepository
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@TestPropertySource(properties = ["investlog.demo-mode.enabled=true"])
class PasswordRecoveryDemoModeTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var mailSettingsRepository: MailSettingsRepository

    @Autowired
    lateinit var userRepository: UserRepository

    @Autowired
    lateinit var dsl: DSLContext

    @Test
    fun `recovery is off in demo mode even with complete and enabled mail settings`() {
        mailSettingsRepository.updateServer(
            MailServerUpdate(
                host = "localhost",
                port = 2525,
                security = MailSecurity.NONE,
                username = null,
                passwordCiphertext = null,
                fromAddress = "investlog@example.com",
                fromName = null,
                publicUrl = "https://investlog.example.com",
            )
        )
        mailSettingsRepository.updateEnabled(true)
        userRepository.createLocalUser("Maria", "demonstracao@example.com", "not-a-real-hash")

        assertTrue(mailSettingsRepository.isConfiguredAndEnabled())

        restTestClient.get()
            .uri("/private/v1/auth/config")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.passwordRecoveryEnabled").isEqualTo(false)

        restTestClient.post()
            .uri("/private/v1/auth/forgot-password")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"demonstracao@example.com"}""")
            .exchange()
            .expectStatus().isAccepted()

        assertEquals(0, dsl.fetchCount(PASSWORD_RECOVERY_ATTEMPTS))
    }
}
