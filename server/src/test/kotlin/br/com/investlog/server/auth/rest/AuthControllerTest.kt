package br.com.investlog.server.auth.rest

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.RestClientTestConfiguration
import br.com.investlog.server.SharedStateReset
import br.com.investlog.server.TestcontainersConfiguration
import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.auth.security.GoogleLinkTokenStore
import br.com.investlog.server.currentTotpCode
import br.com.investlog.server.enrollAndLogin
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestMethodOrder
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.NestedTestConfiguration
import org.springframework.test.context.NestedTestConfiguration.EnclosingConfiguration
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AuthControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var googleLinkTokenStore: GoogleLinkTokenStore

    @Autowired
    lateinit var applicationContext: ApplicationContext

    @BeforeEach
    fun resetSharedState() {
        SharedStateReset(applicationContext as ConfigurableApplicationContext).reset()
    }

    @Test
    @Order(1)
    fun `rejects an unknown email`() {
        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"nobody@example.com","password":"whatever"}""")
            .exchange()
            .expectStatus().isUnauthorized()
    }

    @Test
    @Order(2)
    fun `rejects the wrong password`() {
        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"wrong"}""")
            .exchange()
            .expectStatus().isUnauthorized()
    }

    @Test
    @Order(3)
    fun `enroll returns a secret and a QR code data URI for the admin`() {
        val response = restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<TotpEnrollResponse>()
            .responseBody

        assertTrue(response!!.secretKey.isNotBlank())
        assertTrue(response.qrCodeDataUri.startsWith("data:image/png;base64,"))
    }

    @Test
    @Order(4)
    fun `enroll rejects the wrong password`() {
        restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"wrong"}""")
            .exchange()
            .expectStatus().isUnauthorized()
    }

    @Test
    @Order(5)
    fun `verify rejects an incorrect code, leaving totp disabled`() {
        enrollTotp("admin@admin.com", "admin")

        restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin","code":"000000"}""")
            .exchange()
            .expectStatus().isUnauthorized()

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin"}""")
            .exchange()
            .expectStatus().isEqualTo(202)
    }

    @Test
    @Order(6)
    fun `login returns needs_enrollment while totp is not yet enabled`() {
        enrollTotp("admin@admin.com", "admin")

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin"}""")
            .exchange()
            .expectStatus().isEqualTo(202)
    }

    @Test
    @Order(7)
    fun `completing verification with the correct code enables totp and establishes a session`() {
        val secret = restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<TotpEnrollResponse>()
            .responseBody
            ?.secretKey
            ?: error("Enroll did not return a secret")

        val response = restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin","code":"${currentTotpCode(secret)}"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseBody

        assertEquals("Administrador", response?.name)
        assertEquals("admin@admin.com", response?.email)
        assertEquals(false, response?.demoModeEnabled)
    }

    @Test
    @Order(8)
    fun `enroll rejects a request once totp is already enabled`() {
        enableAdminTotp()

        restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin"}""")
            .exchange()
            .expectStatus().isEqualTo(409)
    }

    @Test
    @Order(9)
    fun `login without a totp code is rejected once totp is enabled`() {
        enableAdminTotp()

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin"}""")
            .exchange()
            .expectStatus().isUnauthorized()
    }

    @Test
    @Order(10)
    fun `login with an incorrect totp code is rejected`() {
        enableAdminTotp()

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin","totpCode":"000000"}""")
            .exchange()
            .expectStatus().isUnauthorized()
    }

    @Test
    @Order(11)
    fun `login with the correct totp code establishes a session`() {
        val adminTotpSecret = enableAdminTotp()

        val response = restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin","totpCode":"${currentTotpCode(adminTotpSecret)}"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseBody

        assertEquals("admin@admin.com", response?.email)
    }

    @Test
    @Order(12)
    fun `session reflects the cookie set by login, and logout clears it`() {
        val adminTotpSecret = enableAdminTotp()

        val cookie = restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin","totpCode":"${currentTotpCode(adminTotpSecret)}"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")
            ?.substringBefore(";")
            ?: error("Login did not set a session cookie")

        restTestClient.get()
            .uri("/private/v1/auth/session")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseBody
            .let { assertEquals("admin@admin.com", it?.email) }

        restTestClient.post()
            .uri("/private/v1/auth/logout")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()

        restTestClient.get()
            .uri("/private/v1/auth/session")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isUnauthorized()
    }

    @Test
    @Order(13)
    fun `linking a Google account via the HTTP endpoint establishes a session`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Vincular HTTP","email":"vincular-http@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

        val token = googleLinkTokenStore.issue(
            googleSub = "google-sub-link-http",
            email = "vincular-http@example.com",
            name = "Vincular HTTP",
            avatarUrl = null,
        )

        val response = restTestClient.post()
            .uri("/private/v1/auth/google/link")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"linkToken":"$token","password":"Senha123"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseBody

        assertEquals("vincular-http@example.com", response?.email)
        assertEquals("GOOGLE", response?.authProvider?.name)
    }

    @Test
    @Order(14)
    fun `wrong password against an unknown, unapproved, or blocked account is indistinguishable`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Enum Pending","email":"enum-pending@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Enum Blocked","email":"enum-blocked@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

        val adminCookie = enrollAndLogin("admin@admin.com", "admin")

        val blockedTargetId = (
            restTestClient.get()
                .uri("/private/v1/users?size=200")
                .header("Cookie", adminCookie)
                .exchange()
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody
                ?.get("content") as List<*>
            )
            .map { it as Map<*, *> }
            .single { it["email"] == "enum-blocked@example.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$blockedTargetId/approve")
            .header("Cookie", adminCookie)
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$blockedTargetId/block")
            .header("Cookie", adminCookie)
            .exchange()
            .expectStatus().isOk()

        val nonexistentDetail = loginErrorDetail("enum-nobody@example.com", "whatever")
        val pendingWrongPasswordDetail = loginErrorDetail("enum-pending@example.com", "wrong-password")
        val blockedWrongPasswordDetail = loginErrorDetail("enum-blocked@example.com", "wrong-password")

        assertEquals("E-mail ou senha inválidos", nonexistentDetail)
        assertEquals(nonexistentDetail, pendingWrongPasswordDetail)
        assertEquals(nonexistentDetail, blockedWrongPasswordDetail)
    }

    @Test
    @Order(15)
    fun `a blocked account's correct password still reveals the account is blocked`() {
        val adminCookie = enrollAndLogin("admin@admin.com", "admin")
        val userId = registerApprovedUser("Revelar Bloqueada", "enum-blocked@example.com", adminCookie)

        restTestClient.patch()
            .uri("/private/v1/users/$userId/block")
            .header("Cookie", adminCookie)
            .exchange()
            .expectStatus().isOk()

        val detail = loginErrorDetail("enum-blocked@example.com", "Senha123")

        assertEquals("Login falhou. Entre em contato com um administrador.", detail)
    }

    private fun loginErrorDetail(email: String, password: String): String? =
        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"$email","password":"$password"}""")
            .exchange()
            .expectStatus().isUnauthorized()
            .returnResult<Map<String, Any?>>()
            .responseBody
            ?.get("detail") as String?

    private fun enableAdminTotp(): String {
        val secret = enrollTotp("admin@admin.com", "admin")

        restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin","code":"${currentTotpCode(secret)}"}""")
            .exchange()
            .expectStatus().isOk()

        return secret
    }

    private fun adminSessionCookie(adminTotpSecret: String): String =
        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin@admin.com","password":"admin","totpCode":"${currentTotpCode(adminTotpSecret)}"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")
            ?.substringBefore(";")
            ?: error("Admin login did not set a session cookie")

    @Test
    @Order(16)
    fun `trusting a device on login lets the next login skip the totp code`() {
        val adminTotpSecret = enableAdminTotp()
        val adminCookie = adminSessionCookie(adminTotpSecret)

        val setCookieHeaders = restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Cookie", adminCookie)
            .body("""{"email":"admin@admin.com","password":"admin","totpCode":"${currentTotpCode(adminTotpSecret)}","trustDevice":true}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders["Set-Cookie"]
            ?: error("Login with trustDevice did not set any cookie")

        val trustedDeviceCookiePair = setCookieHeaders
            .firstOrNull { it.startsWith("trusted_device=") }
            ?.substringBefore(";")
            ?: error("No trusted_device cookie among: $setCookieHeaders")

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Cookie", trustedDeviceCookiePair)
            .body("""{"email":"admin@admin.com","password":"admin"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseBody
            .let { assertEquals("admin@admin.com", it?.email) }
    }

    @Test
    @Order(17)
    fun `revoking a trusted device requires the totp code again next time, without logging out the current session`() {
        val adminTotpSecret = enableAdminTotp()
        val adminCookie = adminSessionCookie(adminTotpSecret)

        val setCookieHeaders = restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Cookie", adminCookie)
            .body("""{"email":"admin@admin.com","password":"admin","totpCode":"${currentTotpCode(adminTotpSecret)}","trustDevice":true}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders["Set-Cookie"]
            ?: error("Login with trustDevice did not set any cookie")

        val trustedDeviceCookiePair = setCookieHeaders
            .firstOrNull { it.startsWith("trusted_device=") }
            ?.substringBefore(";")
            ?: error("No trusted_device cookie among: $setCookieHeaders")
        val sessionCookiePair = setCookieHeaders
            .firstOrNull { !it.startsWith("trusted_device=") }
            ?.substringBefore(";")
            ?: error("No session cookie among: $setCookieHeaders")

        val devices = restTestClient.get()
            .uri("/private/v1/auth/trusted-devices")
            .header("Cookie", sessionCookiePair)
            .exchange()
            .expectStatus().isOk()
            .returnResult<List<Map<String, Any?>>>()
            .responseBody
            ?: error("Trusted-devices list request returned no body")

        val newestDevice = devices.first()
        // Whatever User-Agent (if any) the test HTTP client actually sends, the label must never
        // be blank — the exact parsed value is only meaningfully verified by Task C6's manual pass.
        assertTrue((newestDevice["label"] as? String)?.isNotBlank() == true)

        restTestClient.delete()
            .uri("/private/v1/auth/trusted-devices/${newestDevice["id"]}")
            .header("Cookie", sessionCookiePair)
            .exchange()
            .expectStatus().isNoContent()

        // The revoked device's cookie no longer skips the totp challenge
        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Cookie", trustedDeviceCookiePair)
            .body("""{"email":"admin@admin.com","password":"admin"}""")
            .exchange()
            .expectStatus().isUnauthorized()

        // The session established by the trust-creating login itself is untouched by the revoke
        restTestClient.get()
            .uri("/private/v1/auth/session")
            .header("Cookie", sessionCookiePair)
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseBody
            .let { assertEquals("admin@admin.com", it?.email) }
    }

    @Test
    @Order(18)
    fun `a blocked account's correct password and current code on totp verify returns the blocked error and no session`() {
        val adminTotpSecret = enableAdminTotp()
        val userId = registerApprovedUser("Verificar Bloqueada", "verify-blocked@example.com", adminSessionCookie(adminTotpSecret))
        val secret = enrollTotp("verify-blocked@example.com")

        restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"verify-blocked@example.com","password":"Senha123","code":"${currentTotpCode(secret)}"}""")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$userId/block")
            .header("Cookie", adminSessionCookie(adminTotpSecret))
            .exchange()
            .expectStatus().isOk()

        val result = restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"verify-blocked@example.com","password":"Senha123","code":"${currentTotpCode(secret)}"}""")
            .exchange()
            .expectStatus().isUnauthorized()
            .returnResult<Map<String, Any?>>()

        assertEquals("Login falhou. Entre em contato com um administrador.", result.responseBody?.get("detail"))
        assertTrue(result.responseHeaders.getFirst("Set-Cookie").isNullOrEmpty())
    }

    @Test
    @Order(19)
    fun `totp verify is rejected for an account that already has totp enabled`() {
        val adminCookie = enrollAndLogin("admin@admin.com", "admin")
        registerApprovedUser("Verificar Habilitada", "verify-enabled@example.com", adminCookie)
        val secret = enrollTotp("verify-enabled@example.com")

        restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"verify-enabled@example.com","password":"Senha123","code":"${currentTotpCode(secret)}"}""")
            .exchange()
            .expectStatus().isOk()

        val responseHeaders = restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"verify-enabled@example.com","password":"Senha123","code":"${currentTotpCode(secret)}"}""")
            .exchange()
            .expectStatus().isEqualTo(409)
            .returnResult<Unit>()
            .responseHeaders

        assertTrue(responseHeaders.getFirst("Set-Cookie").isNullOrEmpty())
    }

    @Test
    @Order(20)
    fun `totp enroll is rejected for a blocked account`() {
        val adminCookie = enrollAndLogin("admin@admin.com", "admin")
        val userId = registerApprovedUser("Inscrever Bloqueada", "enroll-blocked@example.com", adminCookie)

        restTestClient.patch()
            .uri("/private/v1/users/$userId/block")
            .header("Cookie", adminCookie)
            .exchange()
            .expectStatus().isOk()

        restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"enroll-blocked@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isUnauthorized()
            .returnResult<Map<String, Any?>>()
            .responseBody
            .let { assertEquals("Login falhou. Entre em contato com um administrador.", it?.get("detail")) }
    }

    private fun registerApprovedUser(name: String, email: String, adminCookie: String): String {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"$name","email":"$email","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

        val userId = (
            restTestClient.get()
                .uri("/private/v1/users?size=200")
                .header("Cookie", adminCookie)
                .exchange()
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody
                ?.get("content") as List<*>
            )
            .map { it as Map<*, *> }
            .single { it["email"] == email }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$userId/approve")
            .header("Cookie", adminCookie)
            .exchange()
            .expectStatus().isOk()

        return userId
    }

    private fun enrollTotp(email: String, password: String = "Senha123"): String =
        restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"$email","password":"$password"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<TotpEnrollResponse>()
            .responseBody
            ?.secretKey
            ?: error("Enroll did not return a secret")

    @Nested
    @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
    @AutoConfigureRestTestClient
    @ActiveProfiles("test")
    @Import(value = [TestcontainersConfiguration::class, RestClientTestConfiguration::class])
    @SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = ["investlog.security.totp.enabled=false"],
    )
    inner class WhenTotpIsNotRequired {

        @Autowired
        lateinit var restTestClient: RestTestClient

        @Test
        fun `login authenticates immediately without enrollment or a totp code`() {
            val response = restTestClient.post()
                .uri("/private/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"admin@admin.com","password":"admin"}""")
                .exchange()
                .expectStatus().isOk()
                .returnResult<SessionResponse>()
                .responseBody

            assertEquals("admin@admin.com", response?.email)
        }
    }

    @Nested
    @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
    @AutoConfigureRestTestClient
    @ActiveProfiles("test")
    @Import(value = [TestcontainersConfiguration::class, RestClientTestConfiguration::class])
    @SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = ["investlog.demo-mode.enabled=true"],
    )
    inner class WhenDemoModeIsEnabled {

        @Autowired
        lateinit var restTestClient: RestTestClient

        @Test
        fun `session reflects demoModeEnabled from the configured property`() {
            val response = restTestClient.get()
                .uri("/private/v1/auth/session")
                .exchange()
                .expectStatus().isOk()
                .returnResult<SessionResponse>()
                .responseBody

            assertEquals(true, response?.demoModeEnabled)
        }
    }

    @Nested
    @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
    @AutoConfigureRestTestClient
    @ActiveProfiles("test")
    @Import(value = [TestcontainersConfiguration::class, RestClientTestConfiguration::class])
    @SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = ["investlog.security.totp.lockout-max-attempts=2", "investlog.security.totp.lockout-base-duration=15s"],
    )
    @TestMethodOrder(MethodOrderer.OrderAnnotation::class)
    inner class WhenTotpAttemptsAreLimited {

        @Autowired
        lateinit var restTestClient: RestTestClient

        @Test
        @Order(1)
        fun `locks the account after the configured number of invalid codes, then unlocks once the window elapses`() {
            restTestClient.post()
                .uri("/private/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"name":"Lockout Test","email":"totp-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isCreated()

            val secret = restTestClient.post()
                .uri("/private/v1/auth/totp/enroll")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isOk()
                .returnResult<TotpEnrollResponse>()
                .responseBody
                ?.secretKey
                ?: error("Enroll did not return a secret")

            restTestClient.post()
                .uri("/private/v1/auth/totp/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-lockout@example.com","password":"Senha123","code":"${currentTotpCode(secret)}"}""")
                .exchange()
                .expectStatus().isOk()

            // Two invalid codes trip the configured max-attempts=2 lockout
            repeat(2) {
                restTestClient.post()
                    .uri("/private/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"email":"totp-lockout@example.com","password":"Senha123","totpCode":"000000"}""")
                    .exchange()
                    .expectStatus().isUnauthorized()
            }

            // The account is now locked out, even with a correct code
            restTestClient.post()
                .uri("/private/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-lockout@example.com","password":"Senha123","totpCode":"${currentTotpCode(secret)}"}""")
                .exchange()
                .expectStatus().isEqualTo(429)
                .returnResult<Map<String, Any?>>()
                .responseBody
                .let { assertEquals("too_many_totp_attempts", it?.get("error")) }

            Thread.sleep(15100)

            restTestClient.post()
                .uri("/private/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-lockout@example.com","password":"Senha123","totpCode":"${currentTotpCode(secret)}"}""")
                .exchange()
                .expectStatus().isOk()
        }

        @Test
        @Order(2)
        fun `admin totp-reset clears an active lockout immediately, without waiting for the window`() {
            restTestClient.post()
                .uri("/private/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"name":"Lockout Reset","email":"totp-reset-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isCreated()

            val secret = restTestClient.post()
                .uri("/private/v1/auth/totp/enroll")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-reset-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isOk()
                .returnResult<TotpEnrollResponse>()
                .responseBody
                ?.secretKey
                ?: error("Enroll did not return a secret")

            restTestClient.post()
                .uri("/private/v1/auth/totp/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-reset-lockout@example.com","password":"Senha123","code":"${currentTotpCode(secret)}"}""")
                .exchange()
                .expectStatus().isOk()

            val targetId = (
                restTestClient.get()
                    .uri("/private/v1/users?size=200")
                    .exchange()
                    .expectStatus().isOk()
                    .returnResult<Map<String, Any?>>()
                    .responseBody
                    ?.get("content") as List<*>
                )
                .map { it as Map<*, *> }
                .single { it["email"] == "totp-reset-lockout@example.com" }["id"] as String

            restTestClient.patch()
                .uri("/private/v1/users/$targetId/totp-reset")
                .exchange()
                .expectStatus().isOk()

            restTestClient.post()
                .uri("/private/v1/auth/totp/enroll")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-reset-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isOk()

            repeat(2) {
                restTestClient.post()
                    .uri("/private/v1/auth/totp/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"email":"totp-reset-lockout@example.com","password":"Senha123","code":"000000"}""")
                    .exchange()
                    .expectStatus().isUnauthorized()
            }

            restTestClient.post()
                .uri("/private/v1/auth/totp/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-reset-lockout@example.com","password":"Senha123","code":"000000"}""")
                .exchange()
                .expectStatus().isEqualTo(429)

            restTestClient.patch()
                .uri("/private/v1/users/$targetId/totp-reset")
                .exchange()
                .expectStatus().isOk()

            // No sleep: a still-401 (not 429) here proves the admin reset cleared the lockout
            // immediately, rather than the assertion coincidentally landing after the window elapsed.
            restTestClient.post()
                .uri("/private/v1/auth/totp/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"totp-reset-lockout@example.com","password":"Senha123","code":"000000"}""")
                .exchange()
                .expectStatus().isUnauthorized()
        }
    }

    @Nested
    @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
    @AutoConfigureRestTestClient
    @ActiveProfiles("test")
    @Import(value = [TestcontainersConfiguration::class, RestClientTestConfiguration::class])
    @SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = ["investlog.security.login.lockout-max-attempts=2", "investlog.security.login.lockout-base-duration=3s"],
    )
    @TestMethodOrder(MethodOrderer.OrderAnnotation::class)
    inner class WhenLoginAttemptsAreLimited {

        @Autowired
        lateinit var restTestClient: RestTestClient

        @Test
        @Order(1)
        fun `locks the account after the configured number of invalid passwords, then unlocks once the window elapses`() {
            restTestClient.post()
                .uri("/private/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"name":"Login Lockout Test","email":"login-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isCreated()

            // Two invalid passwords trip the configured max-attempts=2 lockout
            repeat(2) {
                restTestClient.post()
                    .uri("/private/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"email":"login-lockout@example.com","password":"wrong"}""")
                    .exchange()
                    .expectStatus().isUnauthorized()
            }

            // The account is now locked out, even with the correct password
            restTestClient.post()
                .uri("/private/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"login-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isEqualTo(429)
                .returnResult<Map<String, Any?>>()
                .responseBody
                .let { assertEquals("too_many_login_attempts", it?.get("error")) }

            // The limiter guards every call site through the shared verifyCredentials, not just
            // /auth/login: /auth/totp/enroll is blocked too, for the same account
            restTestClient.post()
                .uri("/private/v1/auth/totp/enroll")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"login-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isEqualTo(429)

            Thread.sleep(3100)

            restTestClient.post()
                .uri("/private/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"login-lockout@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isEqualTo(202)
        }
    }

    @Nested
    @NestedTestConfiguration(EnclosingConfiguration.OVERRIDE)
    @AutoConfigureRestTestClient
    @ActiveProfiles("test")
    @Import(value = [TestcontainersConfiguration::class, RestClientTestConfiguration::class])
    @SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = ["investlog.security.trusted-device.expiry=1s"],
    )
    inner class WhenTrustedDeviceExpiryIsShort {

        @Autowired
        lateinit var restTestClient: RestTestClient

        @Test
        fun `an expired trusted-device cookie no longer skips the totp challenge`() {
            restTestClient.post()
                .uri("/private/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"name":"Expiry Test","email":"trusted-expiry@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isCreated()

            val secret = restTestClient.post()
                .uri("/private/v1/auth/totp/enroll")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"trusted-expiry@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isOk()
                .returnResult<TotpEnrollResponse>()
                .responseBody
                ?.secretKey
                ?: error("Enroll did not return a secret")

            restTestClient.post()
                .uri("/private/v1/auth/totp/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"trusted-expiry@example.com","password":"Senha123","code":"${currentTotpCode(secret)}"}""")
                .exchange()
                .expectStatus().isOk()

            val setCookieHeaders = restTestClient.post()
                .uri("/private/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""{"email":"trusted-expiry@example.com","password":"Senha123","totpCode":"${currentTotpCode(secret)}","trustDevice":true}""")
                .exchange()
                .expectStatus().isOk()
                .returnResult<SessionResponse>()
                .responseHeaders["Set-Cookie"]
                ?: error("Login did not set any cookie")

            val trustedDeviceCookiePair = setCookieHeaders
                .firstOrNull { it.startsWith("trusted_device=") }
                ?.substringBefore(";")
                ?: error("No trusted_device cookie among: $setCookieHeaders")

            Thread.sleep(1100)

            restTestClient.post()
                .uri("/private/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Cookie", trustedDeviceCookiePair)
                .body("""{"email":"trusted-expiry@example.com","password":"Senha123"}""")
                .exchange()
                .expectStatus().isUnauthorized()
        }
    }
}
