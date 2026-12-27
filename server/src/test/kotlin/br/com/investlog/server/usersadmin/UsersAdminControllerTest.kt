package br.com.investlog.server.usersadmin

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.auth.services.AuthService
import br.com.investlog.server.auth.rest.payloads.SessionResponse
import br.com.investlog.server.auth.rest.payloads.TotpEnrollResponse
import br.com.investlog.server.currentTotpCode
import br.com.investlog.server.enrollAndLogin
import br.com.investlog.server.expectDetail
import br.com.investlog.server.expectErrors
import br.com.investlog.server.shared.security.UserRepository
import br.com.investlog.server.usersadmin.rest.payloads.UserAdminResponse
import dev.samstevens.totp.code.DefaultCodeGenerator
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import kotlin.collections.get
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UsersAdminControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var authService: AuthService

    @Autowired
    lateinit var userRepository: UserRepository

    @Test
    fun `list includes the seeded admin`() {
        val response = restTestClient.get()
            .uri("/private/v1/users?size=200")
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        @Suppress("UNCHECKED_CAST")
        val content = response?.get("content") as List<Map<String, Any?>>
        assertTrue(content.any { it["email"] == "admin@admin.com" })
    }

    @Test
    fun `approve sets the user's status to APPROVED`() {
        val targetId = registerUser("Para Aprovar", "aprovar@example.com")

        val response = restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()
            .returnResult<UserAdminResponse>()
            .responseBody

        assertEquals("APPROVED", response?.status?.name)
    }

    @Test
    fun `block is rejected when the target isn't currently APPROVED`() {
        val targetId = registerUser("Ainda Pendente", "ainda-pendente@example.com")

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/block")
            .exchange()
            .expectStatus().isEqualTo(409)
    }

    @Test
    fun `block sets the user's status to BLOCKED once approved`() {
        val targetId = registerApprovedUser("Para Bloquear", "bloquear@example.com")

        val response = restTestClient.patch()
            .uri("/private/v1/users/$targetId/block")
            .exchange()
            .expectStatus().isOk()
            .returnResult<UserAdminResponse>()
            .responseBody

        assertEquals("BLOCKED", response?.status?.name)
    }

    @Test
    fun `unblock is rejected when the target isn't currently BLOCKED`() {
        val targetId = registerApprovedUser("Sem Bloqueio", "sem-bloqueio@example.com")

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/unblock")
            .exchange()
            .expectStatus().isEqualTo(409)
    }

    @Test
    fun `unblock sets the user's status back to APPROVED`() {
        val targetId = registerApprovedUser("Para Desbloquear", "desbloquear@example.com")

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/block")
            .exchange()
            .expectStatus().isOk()

        val response = restTestClient.patch()
            .uri("/private/v1/users/$targetId/unblock")
            .exchange()
            .expectStatus().isOk()
            .returnResult<UserAdminResponse>()
            .responseBody

        assertEquals("APPROVED", response?.status?.name)
    }

    @Test
    fun `a blocked user's login fails with a generic error and no session cookie`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Bloqueada","email":"bloqueada@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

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
            .single { it["email"] == "bloqueada@example.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/block")
            .exchange()
            .expectStatus().isOk()

        val responseHeaders = restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"bloqueada@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isUnauthorized()
            .returnResult<Unit>()
            .responseHeaders

        assertTrue(responseHeaders.getFirst("Set-Cookie").isNullOrEmpty())
    }

    @Test
    fun `approve on an unknown id returns 404`() {
        restTestClient.patch()
            .uri("/private/v1/users/00000000-0000-0000-0000-000000000000/approve")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `role change promotes the target user to admin`() {
        val targetId = registerUser("Para Promover", "promover@example.com")

        val response = restTestClient.patch()
            .uri("/private/v1/users/$targetId/role")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"role":"ADMIN"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<UserAdminResponse>()
            .responseBody

        assertEquals("ADMIN", response?.role?.name)
    }

    @Test
    fun `role change rejects targeting your own account`() {
        val adminId = (
            restTestClient.get()
                .uri("/private/v1/users?size=200")
                .exchange()
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody
                ?.get("content") as List<*>
            )
            .map { it as Map<*, *> }
            .single { it["email"] == "admin@admin.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$adminId/role")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"role":"USER"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Esta ação não pode ser aplicada à sua própria conta")
    }

    @Test
    fun `totp reset clears the enabled flag`() {
        val targetId = registerUser("Para Redefinir", "redefinir-autenticador@example.com")

        val response = restTestClient.patch()
            .uri("/private/v1/users/$targetId/totp-reset")
            .exchange()
            .expectStatus().isOk()
            .returnResult<UserAdminResponse>()
            .responseBody

        assertEquals(false, response?.totpEnabled)
    }

    @Test
    fun `delete rejects targeting your own account`() {
        val adminId = (
            restTestClient.get()
                .uri("/private/v1/users?size=200")
                .exchange()
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody
                ?.get("content") as List<*>
            )
            .map { it as Map<*, *> }
            .single { it["email"] == "admin@admin.com" }["id"] as String

        restTestClient.delete()
            .uri("/private/v1/users/$adminId")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Esta ação não pode ser aplicada à sua própria conta")
    }

    @Test
    fun `delete removes the target user`() {
        val targetId = registerUser("Para Excluir", "excluir@example.com")

        restTestClient.delete()
            .uri("/private/v1/users/$targetId")
            .exchange()
            .expectStatus().isNoContent()

        val response = restTestClient.get()
            .uri("/private/v1/users?size=200")
            .exchange()
            .expectStatus().isOk()
            .returnResult<Map<String, Any?>>()
            .responseBody

        @Suppress("UNCHECKED_CAST")
        val content = response?.get("content") as List<Map<String, Any?>>
        assertTrue(content.none { it["email"] == "excluir@example.com" })
    }

    @Test
    fun `blocking a user revokes their already-open session on the next request, without a new login`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Sessão Aberta","email":"sessao@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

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
            .single { it["email"] == "sessao@example.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()

        val secret = restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"sessao@example.com","password":"Senha123"}""")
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
            .body("""{"email":"sessao@example.com","password":"Senha123","code":"$code"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")
            ?.substringBefore(";")
            ?: error("Verify did not set a session cookie")

        // The session's cached authorities now say STATUS_APPROVED. Blocking the user changes
        // the database but cannot reach into that already-issued session.
        restTestClient.patch()
            .uri("/private/v1/users/$targetId/block")
            .exchange()
            .expectStatus().isOk()

        // The filter chain alone would still admit this request (its cached authority is stale) —
        // this must be blocked by SecurityContextCurrentUserProvider's fresh status re-check
        // instead, proving the gap from Task 1 Step 11 is actually closed, not just unit-level.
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
    fun `block rejects targeting your own account`() {
        val adminId = (
            restTestClient.get()
                .uri("/private/v1/users?size=200")
                .exchange()
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody
                ?.get("content") as List<*>
            )
            .map { it as Map<*, *> }
            .single { it["email"] == "admin@admin.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$adminId/block")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Esta ação não pode ser aplicada à sua própria conta")
    }

    @Test
    fun `a non-admin user is forbidden from the users-admin endpoints`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Não Admin","email":"naoadmin@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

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
            .single { it["email"] == "naoadmin@example.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()

        val secret = restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"naoadmin@example.com","password":"Senha123"}""")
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
            .body("""{"email":"naoadmin@example.com","password":"Senha123","code":"$code"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")
            ?.substringBefore(";")
            ?: error("Verify did not set a session cookie")

        restTestClient.get()
            .uri("/private/v1/users")
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isEqualTo(403)
    }

    @Test
    fun `admin password reset updates a LOCAL user's password, allowing login with the new one`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Redefinir Senha","email":"redefinir-senha@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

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
            .single { it["email"] == "redefinir-senha@example.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/password")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"newPassword":"senhaNova789"}""")
            .exchange()
            .expectStatus().isOk()

        // 202 (needs_enrollment) rather than 401 proves the new password was accepted.
        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"redefinir-senha@example.com","password":"senhaNova789"}""")
            .exchange()
            .expectStatus().isEqualTo(202)
    }

    @Test
    fun `admin password reset rejects targeting your own account`() {
        val adminId = (
            restTestClient.get()
                .uri("/private/v1/users?size=200")
                .exchange()
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody
                ?.get("content") as List<*>
            )
            .map { it as Map<*, *> }
            .single { it["email"] == "admin@admin.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$adminId/password")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"newPassword":"senhaNova789"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Esta ação não pode ser aplicada à sua própria conta")
    }

    @Test
    fun `admin password reset rejects a Google-linked account`() {
        val servletRequest = MockHttpServletRequest()
        val servletResponse = MockHttpServletResponse()

        authService.handleGoogleLogin(
            googleSub = "google-sub-admin-password-reset-test",
            email = "googleuser-admin-reset@example.com",
            name = "Google User",
            avatarUrl = null,
            servletRequest = servletRequest,
            servletResponse = servletResponse,
        )

        val user = userRepository.findByEmail("googleuser-admin-reset@example.com")!!

        restTestClient.patch()
            .uri("/private/v1/users/${user.externalId}/approve")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/${user.externalId}/password")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"newPassword":"senhaNova789"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Redefinições de senha estão disponíveis apenas para contas locais")
    }

    @Test
    fun `admin password reset rejects a new password shorter than 8 characters`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Senha Curta","email":"senha-curta-admin@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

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
            .single { it["email"] == "senha-curta-admin@example.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/password")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"newPassword":"1234567"}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("newPassword deve ter entre 8 e 128 caracteres", "newPassword deve conter ao menos uma letra maiúscula")
    }

    @Test
    fun `admin password reset rejects a new password without an uppercase letter`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Sem Maiuscula","email":"senha-semmaiuscula-admin@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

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
            .single { it["email"] == "senha-semmaiuscula-admin@example.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/password")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"newPassword":"semmaiuscula123"}""")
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
    fun `admin password reset rejects a new password without a number`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Sem Numero","email":"senha-semnumero-admin@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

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
            .single { it["email"] == "senha-semnumero-admin@example.com" }["id"] as String

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/approve")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$targetId/password")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"newPassword":"SemNumeroAqui"}""")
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
    fun `an admin session opened before that admin is blocked is rejected by every users-admin operation`() {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Admin Bloqueado","email":"admin-bloqueado@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Aguardando","email":"aguardando@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

        val blockedAdminId = userByEmail("admin-bloqueado@example.com")["id"] as String
        val pendingUserId = userByEmail("aguardando@example.com")["id"] as String
        val totpEnabledUserId = registerApprovedUser("Com Autenticador", "com-autenticador@example.com")
        enrollAndVerifyTotp("com-autenticador@example.com")

        restTestClient.patch()
            .uri("/private/v1/users/$blockedAdminId/approve")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$blockedAdminId/role")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"role":"ADMIN"}""")
            .exchange()
            .expectStatus().isOk()

        val secret = restTestClient.post()
            .uri("/private/v1/auth/totp/enroll")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin-bloqueado@example.com","password":"Senha123"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<TotpEnrollResponse>()
            .responseBody
            ?.secretKey
            ?: error("Enroll did not return a secret")

        val code = DefaultCodeGenerator().generate(secret, System.currentTimeMillis() / 1000L / 30L)

        val blockedAdminCookie = restTestClient.post()
            .uri("/private/v1/auth/totp/verify")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"admin-bloqueado@example.com","password":"Senha123","code":"$code"}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders
            .getFirst("Set-Cookie")
            ?.substringBefore(";")
            ?: error("Verify did not set a session cookie")

        restTestClient.patch()
            .uri("/private/v1/users/$blockedAdminId/block")
            .exchange()
            .expectStatus().isOk()

        restTestClient.get()
            .uri("/private/v1/users")
            .header("Cookie", blockedAdminCookie)
            .exchange()
            .expectStatus().isEqualTo(403)
            .returnResult<Map<String, Any?>>()
            .responseBody
            .let { assertEquals("pending_approval", it?.get("error")) }

        listOf(
            "/private/v1/users/$blockedAdminId/unblock",
            "/private/v1/users/$pendingUserId/approve",
            "/private/v1/users/$totpEnabledUserId/totp-reset",
        ).forEach { uri ->
            restTestClient.patch()
                .uri(uri)
                .header("Cookie", blockedAdminCookie)
                .exchange()
                .expectStatus().isEqualTo(403)
                .returnResult<Map<String, Any?>>()
                .responseBody
                .let { assertEquals("pending_approval", it?.get("error"), uri) }
        }

        assertEquals("BLOCKED", userByEmail("admin-bloqueado@example.com")["status"])
        assertEquals("PENDING", userByEmail("aguardando@example.com")["status"])
        assertEquals(true, userByEmail("com-autenticador@example.com")["totpEnabled"])
    }

    @Test
    fun `admin totp reset revokes the account's trusted devices, so the next login asks for a code from the new authenticator`() {
        val email = "trusted-reset@example.com"
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Dispositivo Confiável","email":"$email","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

        val userId = userByEmail(email)["id"] as String
        restTestClient.patch()
            .uri("/private/v1/users/$userId/approve")
            .exchange()
            .expectStatus().isOk()

        enrollAndVerifyTotp(email)

        val trustedDeviceCookie = restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"email":"$email","password":"Senha123","totpCode":"${currentTotpCode(findTotpSecret(email))}","trustDevice":true}""")
            .exchange()
            .expectStatus().isOk()
            .returnResult<SessionResponse>()
            .responseHeaders["Set-Cookie"]
            ?.firstOrNull { it.startsWith("trusted_device=") }
            ?.substringBefore(";")
            ?: error("Login with trustDevice did not set a trusted_device cookie")

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Cookie", trustedDeviceCookie)
            .body("""{"email":"$email","password":"Senha123"}""")
            .exchange()
            .expectStatus().isOk()

        restTestClient.patch()
            .uri("/private/v1/users/$userId/totp-reset")
            .exchange()
            .expectStatus().isOk()

        enrollAndVerifyTotp(email)

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Cookie", trustedDeviceCookie)
            .body("""{"email":"$email","password":"Senha123"}""")
            .exchange()
            .expectStatus().isUnauthorized()
            .returnResult<Map<String, Any?>>()
            .responseBody
            .let { assertEquals("totp_required", it?.get("error")) }

        restTestClient.post()
            .uri("/private/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .header("Cookie", trustedDeviceCookie)
            .body("""{"email":"$email","password":"Senha123","totpCode":"${currentTotpCode(findTotpSecret(email))}"}""")
            .exchange()
            .expectStatus().isOk()
    }

    private fun registerUser(name: String, email: String): String {
        restTestClient.post()
            .uri("/private/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"$name","email":"$email","password":"Senha123"}""")
            .exchange()
            .expectStatus().isCreated()

        return userByEmail(email)["id"] as String
    }

    private fun registerApprovedUser(name: String, email: String): String {
        val userId = registerUser(name, email)

        restTestClient.patch()
            .uri("/private/v1/users/$userId/approve")
            .exchange()
            .expectStatus().isOk()

        return userId
    }

    private fun enrollAndVerifyTotp(email: String) {
        enrollAndLogin(email, "Senha123")
    }

    private fun findTotpSecret(email: String): String =
        userRepository.findTotpSecretByEmail(email) ?: error("No TOTP secret stored for $email")

    private fun userByEmail(email: String): Map<*, *> =
        (
            restTestClient.get()
                .uri("/private/v1/users?size=200")
                .exchange()
                .expectStatus().isOk()
                .returnResult<Map<String, Any?>>()
                .responseBody
                ?.get("content") as List<*>
            )
            .map { it as Map<*, *> }
            .single { it["email"] == email }
}
