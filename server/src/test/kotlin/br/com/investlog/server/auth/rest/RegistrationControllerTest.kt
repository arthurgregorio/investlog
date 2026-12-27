package br.com.investlog.server.auth.rest

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.enrollAndLogin
import br.com.investlog.server.expectErrors
import dev.samstevens.totp.code.DefaultCodeGenerator
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RegistrationControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Test
    fun `register creates a pending local user`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Nova Usuária","email":"nova@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()
    }

    @Test
    fun `duplicate email registration responds identically to a new registration, without overwriting the existing account`() {
        register("duplicada@example.com")

        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Outra Pessoa","email":"duplicada@example.com","password":"OutraSenha1"}""")
            .exchange()
            .expectStatus().isCreated()

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"duplicada@example.com","password":"outrasenha"}""")
            .exchange()
            .expectStatus().isUnauthorized()

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"duplicada@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isEqualTo(202)
    }

    @Test
    fun `a pending user can log in after totp enrollment but is forbidden from private endpoints`() {
        register("pendente-sem-acesso@example.com")

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"pendente-sem-acesso@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isEqualTo(202)

        val secret = restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"pendente-sem-acesso@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<TotpEnrollResponse>()
            .responseBody
            ?.secretKey
            ?: error("Enroll did not return a secret")

        val code = DefaultCodeGenerator().generate(secret, System.currentTimeMillis() / 1000L / 30L)

        val cookie = restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"pendente-sem-acesso@example.com","password":"Senha123","code":"$code"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")
            ?.substringBefore(";")
            ?: error("Verify did not set a session cookie")

        restTestClient.get()
            .uri("/private/v1/profile")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isEqualTo(403)
            .returnResult<Map<String, Any?>>()
            .responseBody
            .let { assertEquals("pending_approval", it?.get("error")) }
    }

    @Test
    fun `a pending user can still check their session and log out`() {
        register("pendente-com-sessao@example.com")
        val cookie = enrollAndLogin("pendente-com-sessao@example.com", "Senha123")

        restTestClient.get()
            .uri("/private/v1/auth/session")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseBody
            .let { assertEquals("PENDING", it?.status?.name) }

        restTestClient.post()
            .uri("/private/v1/auth/logout")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
    }

    @Test
    fun `registration rejects a password shorter than 8 characters`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Teste","email":"curta@example.com","password":"1234567"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("password deve ter entre 8 e 128 caracteres", "password deve conter ao menos uma letra maiúscula")
    }

    @Test
    fun `registration rejects a password without an uppercase letter`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Teste","email":"semmaiuscula@example.com","password":"semmaiuscula123"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody
            .let {
                @Suppress("UNCHECKED_CAST")
                val errors = it?.get("errors") as List<String>
                assertTrue(errors.any { message -> message.contains("letra maiúscula") })
            }
    }

    @Test
    fun `registration rejects a password without a number`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Teste","email":"semnumero@example.com","password":"SemNumeroAqui"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody
            .let {
                @Suppress("UNCHECKED_CAST")
                val errors = it?.get("errors") as List<String>
                assertTrue(errors.any { message -> message.contains("número") })
            }
    }

    @Test
    fun `registration rejects a name containing a control character`() {
        listOf("\\n", "\\r", "\\r\\n", "\\t", "\\u0000", "\\u001b", "\\u007f", "\\u0085", "\\u2028", "\\u2029").forEach { escape ->
            restTestClient.post()
                .uri("/private/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"name":"Nome${escape}Forjado","email":"controle@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0]").isEqualTo("name não pode conter caracteres de controle")
        }
    }

    @Test
    fun `registration accepts a name with accents, apostrophes and ordinary spaces`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"João D'Ávila Ñandú","email":"acentos@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()
    }

    private fun register(email: String) {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Nova Usuária","email":"$email","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()
    }
}
