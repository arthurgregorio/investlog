package br.com.investlog.server.auth.rest

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.system.tables.references.USERS
import br.com.investlog.server.shared.security.UserRepository
import org.jooq.DSLContext
import org.mockito.Mockito.clearInvocations
import org.mockito.Mockito.mockingDetails
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.TestPropertySource
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertContains
import kotlin.test.Test
import kotlin.test.assertEquals

@TestPropertySource(properties = ["investlog.security.ip-lockout.max-attempts=1000"])
class LoginEnumerationTest : BaseIntegrationTest() {

    @LocalServerPort
    var port: Int = 0

    @Autowired
    lateinit var userRepository: UserRepository

    @Autowired
    lateinit var dsl: DSLContext

    @MockitoSpyBean
    lateinit var passwordEncoder: PasswordEncoder

    private val httpClient = HttpClient.newHttpClient()

    private data class Answer(val status: Int, val body: String)

    @Test
    fun `ten wrong passwords give the same answers for a registered, a Google and an unknown e-mail`() {
        createLocalAccount("registrada@example.com")
        userRepository.createGoogleUser("google-enumeracao", "google-enumeracao@example.com", "Gabriel", null)

        val registered = List(10) { login("registrada@example.com", "Errada123") }
        val google = List(10) { login("google-enumeracao@example.com", "Errada123") }
        val unknown = List(10) { login("desconhecida@example.com", "Errada123") }

        assertEquals(List(5) { 401 } + List(5) { 429 }, registered.map { it.status })
        assertEquals(registered, google)
        assertEquals(registered, unknown)
    }

    @Test
    fun `a registered, a Google and an unknown e-mail each run bcrypt once, with the same cost`() {
        createLocalAccount("uma-vez@example.com")
        userRepository.createGoogleUser("google-uma-vez", "google-uma-vez@example.com", "Gabriel", null)

        listOf("uma-vez@example.com", "google-uma-vez@example.com", "ninguem@example.com").forEach { email ->
            clearInvocations(passwordEncoder)

            assertEquals(401, login(email, "Errada123").status)

            val comparedHashes = mockingDetails(passwordEncoder).invocations
                .filter { invocation -> invocation.method.name == "matches" }
                .map { invocation -> invocation.arguments[1] as String }
            assertEquals(1, comparedHashes.size, email)
            assertEquals(BCRYPT_PREFIX to BCRYPT_LENGTH, comparedHashes.single().take(7) to comparedHashes.single().length, email)
        }
    }

    @Test
    fun `the right password works with the e-mail in any case and with surrounding spaces`() {
        createLocalAccount("Caixa.Alta@Example.com")

        assertEquals(202, login("caixa.alta@example.com", PASSWORD).status)
        assertEquals(202, login("  CAIXA.ALTA@EXAMPLE.COM ", PASSWORD).status)
    }

    @Test
    fun `an account stored with capitals before the change still logs in`() {
        val account = createLocalAccount("legada@example.com")
        dsl.update(USERS).set(USERS.EMAIL, "Legada@Example.com").where(USERS.ID.eq(account)).execute()

        assertEquals(202, login("legada@example.com", PASSWORD).status)
    }

    @Test
    fun `changing the case of the e-mail does not give more attempts`() {
        createLocalAccount("bloqueio@example.com")
        val variants = listOf("bloqueio@example.com", "Bloqueio@example.com", "BLOQUEIO@example.com", " bloqueio@example.com", "bloqueio@EXAMPLE.com")

        variants.forEach { email -> assertEquals(401, login(email, "Errada123").status) }

        assertEquals(429, login("BloQueio@Example.Com", PASSWORD).status)
    }

    @Test
    fun `registering an existing e-mail in another case answers like a duplicate and creates nothing`() {
        assertEquals(201, register("Repetida@Example.com").status)
        val duplicate = register("repetida@example.com")

        assertEquals(duplicate, register("  REPETIDA@example.COM "))
        assertEquals(201, duplicate.status)
        assertEquals(listOf("repetida@example.com"), dsl.select(USERS.EMAIL).from(USERS).where(USERS.EMAIL.containsIgnoreCase("repetida")).fetch(USERS.EMAIL))
    }

    @Test
    fun `an e-mail longer than an address can be is refused before anything is kept about it`() {
        val oversized = "a".repeat(243) + "@example.com"

        clearInvocations(passwordEncoder)

        listOf(
            login(oversized, PASSWORD),
            post("totp/enroll", """{"email":"$oversized","password":"$PASSWORD"}"""),
            post("totp/verify", """{"email":"$oversized","password":"$PASSWORD","code":"000000"}"""),
        ).forEach { answer ->
            assertEquals(400, answer.status)
            assertContains(answer.body, """"errors":["email deve ter no máximo 254 caracteres"]""")
        }
        assertEquals(emptyList(), mockingDetails(passwordEncoder).invocations.toList())
    }

    private fun createLocalAccount(email: String): Long =
        userRepository.createLocalUser("Conta", email, passwordEncoder.encode(PASSWORD)!!).id

    private fun login(email: String, password: String): Answer =
        post("login", """{"email":"$email","password":"$password"}""")

    private fun register(email: String): Answer =
        post("register", """{"name":"Conta","email":"$email","password":"$PASSWORD"}""")

    private fun post(endpoint: String, body: String): Answer {
        val request = HttpRequest.newBuilder(URI("http://localhost:$port/private/v1/auth/$endpoint"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        return Answer(response.statusCode(), response.body().replace(TIMESTAMP, ""))
    }

    companion object {
        private const val PASSWORD = "Senha123"
        private const val BCRYPT_PREFIX = "\$2a\$10\$"
        private const val BCRYPT_LENGTH = 60
        private val TIMESTAMP = Regex(",\"timestamp\":\"[^\"]*\"")
    }
}
