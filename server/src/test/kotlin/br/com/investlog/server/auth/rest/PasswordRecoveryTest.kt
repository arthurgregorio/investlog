package br.com.investlog.server.auth.rest

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.auth.services.TotpService
import br.com.investlog.server.jooq.system.tables.references.MAIL_SETTINGS
import br.com.investlog.server.jooq.system.tables.references.PASSWORD_RECOVERY_ATTEMPTS
import br.com.investlog.server.jooq.system.tables.references.TRUSTED_DEVICES
import br.com.investlog.server.jooq.system.tables.references.USERS
import br.com.investlog.server.mail.repositories.MailServerUpdate
import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.rest.payloads.MailSecurity
import br.com.investlog.server.mail.services.MailMessage
import br.com.investlog.server.mail.services.MailRequested
import br.com.investlog.server.shared.security.AdminAccount
import br.com.investlog.server.shared.security.CurrentUser
import br.com.investlog.server.shared.security.SecureTokens
import br.com.investlog.server.shared.security.UserRepository
import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetupTest
import dev.samstevens.totp.code.DefaultCodeGenerator
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import org.awaitility.Awaitility.await
import org.jooq.DSLContext
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeEach
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.ApplicationEventPublisher
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.TestPropertySource
import java.net.URI
import java.net.URLDecoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@TestPropertySource(properties = ["server.forward-headers-strategy=native"])
class PasswordRecoveryTest : BaseIntegrationTest() {

    @Autowired
    lateinit var userRepository: UserRepository

    @Autowired
    lateinit var mailSettingsRepository: MailSettingsRepository

    @Autowired
    lateinit var passwordEncoder: PasswordEncoder

    @Autowired
    lateinit var totpService: TotpService

    @Autowired
    lateinit var applicationEventPublisher: ApplicationEventPublisher

    @Autowired
    lateinit var dsl: DSLContext

    @LocalServerPort
    var port: Int = 0

    private val httpClient = HttpClient.newHttpClient()

    @BeforeEach
    fun prepareMail() {
        mailSettingsRepository.updateServer(serverUpdate())
        mailSettingsRepository.updateEnabled(true)
    }

    @Test
    fun `a user asks for a link, sets a new password with it and signs in with that one only`() {
        val account = createAccount("maria.souza+teste@example.com")

        assertEquals(202, forgotPassword(account.email).statusCode())

        val link = linkIn(awaitMessages(account.email, RECOVERY_SUBJECT, 1).single())

        assertTrue(link.url.startsWith("$PUBLIC_URL/recover-password?token="), link.url)
        assertTrue(link.url.endsWith("&email=maria.souza%2Bteste%40example.com"), link.url)
        assertEquals(account.email, link.email)

        val recovery = recoverPassword(link.token, link.email)

        assertEquals(204, recovery.statusCode())
        assertTrue(recovery.headers().firstValue("Set-Cookie").isEmpty)
        assertEquals(401, login(account, OLD_PASSWORD).statusCode())
        assertEquals(200, login(account, NEW_PASSWORD).statusCode())
    }

    @Test
    fun `the user is told that the password changed, in their accent color`() {
        val account = createAccount("aviso@example.com")
        dsl.update(USERS).set(USERS.ACCENT_COLOR, "teal").where(USERS.ID.eq(account.id)).execute()

        val link = requestLink(account.email)
        recoverPassword(link.token, link.email)

        val (plainText, html) = partsOf(awaitMessages(account.email, CHANGED_SUBJECT, 1).single())

        assertTrue(CHANGED_AT.containsMatchIn(plainText), plainText)
        assertTrue(plainText.contains("Como Recuperação de senha"), plainText)
        assertTrue(plainText.contains("Recuperar acesso: $PUBLIC_URL/forgot-password"), plainText)
        assertTrue(html.contains("background-color: #087f5b; border-radius: 8px"), html)
    }

    @Test
    fun `a recovery ends the open sessions, clears the login lockout and still asks for the code`() {
        val account = createAccount("sessoes@example.com")
        val sessions = List(2) { sessionOf(login(account, OLD_PASSWORD)) }
        val clientIp = nextClientIp()
        dsl.insertInto(TRUSTED_DEVICES)
            .set(TRUSTED_DEVICES.USER_ID, account.id)
            .set(TRUSTED_DEVICES.TOKEN_HASH, "dispositivo-de-sessoes")
            .set(TRUSTED_DEVICES.LABEL, "Firefox")
            .set(TRUSTED_DEVICES.EXPIRES_AT, OffsetDateTime.now().plusDays(1))
            .execute()

        sessions.forEach { session -> assertEquals(200, profileStatus(session)) }
        repeat(5) { login(account, "SenhaErrada1", clientIp) }
        assertEquals(429, login(account, OLD_PASSWORD, clientIp).statusCode())

        val link = requestLink(account.email)
        assertEquals(204, recoverPassword(link.token, link.email).statusCode())

        sessions.forEach { session -> assertEquals(401, profileStatus(session)) }

        val withoutCode = post("login", """{"email":"${account.email}","password":"$NEW_PASSWORD"}""", clientIp)

        assertEquals(401, withoutCode.statusCode())
        assertTrue(withoutCode.body().contains("totp_required"), withoutCode.body())
        assertEquals(200, login(account, NEW_PASSWORD, clientIp).statusCode())
        assertEquals(1, dsl.fetchCount(TRUSTED_DEVICES, TRUSTED_DEVICES.USER_ID.eq(account.id)))
    }

    @Test
    fun `a pending or blocked account stays as it was after a recovery`() {
        listOf(CurrentUser.Status.PENDING, CurrentUser.Status.BLOCKED).forEach { status ->
            val account = createAccount("status-${status.name.lowercase()}@example.com")
            dsl.update(USERS).set(USERS.STATUS, status.name).where(USERS.ID.eq(account.id)).execute()

            val link = requestLink(account.email)
            assertEquals(204, recoverPassword(link.token, link.email).statusCode())

            assertEquals(status, userRepository.findByEmail(account.email)?.status)
        }
    }

    @Test
    fun `known, unknown, Google and main administrator emails get the same answer and only the first stores and sends`() {
        val account = createAccount("conhecida@example.com")
        userRepository.createGoogleUser("google-recuperacao", "google@example.com", "Gabriel", null)
        val attemptsBefore = dsl.fetchCount(PASSWORD_RECOVERY_ATTEMPTS)

        val known = answerOf(forgotPassword(account.email))

        assertEquals(known, answerOf(forgotPassword("desconhecida@example.com")))
        assertEquals(known, answerOf(forgotPassword("google@example.com")))
        assertEquals(known, answerOf(forgotPassword(AdminAccount.EMAIL)))
        assertEquals(known, answerOf(forgotPassword(" ADMIN@admin.com ")))
        assertEquals(202, known.status)
        assertEquals("", known.body)

        assertEquals(attemptsBefore + 1, dsl.fetchCount(PASSWORD_RECOVERY_ATTEMPTS))

        awaitMessages(account.email, RECOVERY_SUBJECT, 1)
        awaitSentinel()
        assertEquals(1, messagesTo(account.email).size)
        listOf("desconhecida@example.com", "google@example.com", AdminAccount.EMAIL, "ADMIN@admin.com").forEach { email ->
            assertEquals(emptyList(), messagesTo(email))
        }
    }

    @Test
    fun `the lookup ignores case and surrounding spaces, and the exact match wins`() {
        val lowerCase = createAccount("mesma.pessoa@example.com")
        val mixedCase = createAccount("Mesma.Pessoa@example.com")

        assertEquals(mixedCase.email, requestLink(" Mesma.Pessoa@example.com ", mixedCase.email).email)
        assertEquals(lowerCase.email, requestLink("mesma.pessoa@example.com").email)

        val single = createAccount("Unica@Example.com")
        val link = requestLink("  unica@example.COM ", single.email)

        assertEquals(single.email, link.email)
        assertEquals(204, recoverPassword(link.token, " UNICA@example.com ").statusCode())
        assertEquals(200, login(single, NEW_PASSWORD).statusCode())
    }

    @Test
    fun `an unknown, used or expired token and one combined with another email get the same refusal`() {
        val account = createAccount("recusas@example.com")
        val other = createAccount("outra-recusas@example.com")
        val link = requestLink(account.email)

        val unknown = recoverPassword("token-que-nunca-existiu", account.email)
        val blank = recoverPassword("", "")
        val otherEmail = recoverPassword(link.token, other.email)
        val unknownEmail = recoverPassword(link.token, "ninguem@example.com")

        dsl.update(PASSWORD_RECOVERY_ATTEMPTS)
            .set(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT, OffsetDateTime.now().minusSeconds(1))
            .where(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(account.id))
            .execute()
        val expired = recoverPassword(link.token, account.email)

        dsl.update(PASSWORD_RECOVERY_ATTEMPTS)
            .set(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT, OffsetDateTime.now().plusHours(1))
            .where(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(account.id))
            .execute()
        assertEquals(204, recoverPassword(link.token, account.email).statusCode())
        val used = recoverPassword(link.token, account.email, "TerceiraSenha3")

        val refusals = listOf(unknown, blank, otherEmail, unknownEmail, expired, used)

        refusals.forEach(::assertInvalidToken)
        assertEquals(1, refusals.map { refusal -> refusal.body().replace(TIMESTAMP, "") }.toSet().size)
        assertEquals(200, login(account, NEW_PASSWORD).statusCode())
        assertEquals(200, login(other, OLD_PASSWORD).statusCode())
    }

    @Test
    fun `a token of an account that is now Google, or of the main administrator, is refused`() {
        val account = createAccount("virou-google@example.com")
        val link = requestLink(account.email)
        userRepository.linkGoogleAccount(account.id, "google-depois-do-link")

        assertInvalidToken(recoverPassword(link.token, account.email))
        assertEquals(null, userRepository.findPasswordHashByEmail(account.email))

        val administratorHash = userRepository.findPasswordHashByEmail(AdminAccount.EMAIL)
        storeAttempt(assertNotNull(userRepository.findByEmail(AdminAccount.EMAIL)).id, "token-do-administrador")

        assertInvalidToken(recoverPassword("token-do-administrador", AdminAccount.EMAIL))
        assertEquals(administratorHash, userRepository.findPasswordHashByEmail(AdminAccount.EMAIL))
    }

    @Test
    fun `a password that breaks the rules answers the validation errors and leaves the link usable`() {
        val account = createAccount("regras@example.com")
        val link = requestLink(account.email)

        listOf("", "Curta1", "semmaiuscula1", "SemNumero", "Aa1" + "a".repeat(126)).forEach { password ->
            val response = recoverPassword(link.token, link.email, password)

            assertEquals(400, response.statusCode())
            assertTrue(response.body().contains("\"errors\":[\"password"), response.body())
        }

        assertEquals(204, recoverPassword(link.token, link.email).statusCode())
    }

    @Test
    fun `a blank or oversized email is refused by validation`() {
        assertEquals(400, forgotPassword(" ").statusCode())
        assertEquals(400, forgotPassword("a".repeat(255)).statusCode())
    }

    @Test
    fun `asking again within 5 minutes does nothing, and a used, expired or older link does not block a new one`() {
        val account = createAccount("intervalo@example.com")

        val first = requestLink(account.email)
        assertEquals(202, forgotPassword(account.email).statusCode())
        assertEquals(1, attemptsOf(account))

        ageAttempts(account, minutes = 4)
        assertEquals(202, forgotPassword(account.email).statusCode())
        assertEquals(1, attemptsOf(account))
        awaitSentinel()
        assertEquals(1, messagesTo(account.email).size)

        ageAttempts(account, minutes = 2)
        val second = requestLink(account.email)
        assertNotEquals(first.token, second.token)
        assertEquals(2, attemptsOf(account))

        assertEquals(204, recoverPassword(second.token, second.email).statusCode())
        requestLink(account.email)
        assertEquals(3, attemptsOf(account))

        dsl.update(PASSWORD_RECOVERY_ATTEMPTS)
            .set(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT, OffsetDateTime.now().minusSeconds(1))
            .where(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(account.id))
            .execute()
        requestLink(account.email)
        assertEquals(4, attemptsOf(account))
    }

    @Test
    fun `a recovery cancels the other unused links of that account only`() {
        val account = createAccount("varios-links@example.com")
        val other = createAccount("outro-link@example.com")
        val older = requestLink(account.email)
        ageAttempts(account, minutes = 6)
        val newer = requestLink(account.email)
        val otherLink = requestLink(other.email)

        assertEquals(204, recoverPassword(newer.token, newer.email).statusCode())

        assertInvalidToken(recoverPassword(older.token, older.email, "TerceiraSenha3"))
        assertEquals(200, login(account, NEW_PASSWORD).statusCode())
        assertEquals(204, recoverPassword(otherLink.token, otherLink.email).statusCode())
    }

    @Test
    fun `a link lasts 3 hours`() {
        val account = createAccount("validade@example.com")
        val before = OffsetDateTime.now()

        requestLink(account.email)

        val expiresAt = dsl.select(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT)
            .from(PASSWORD_RECOVERY_ATTEMPTS)
            .where(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(account.id))
            .fetchSingle(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT)!!

        assertTrue(expiresAt > before.plusHours(3).minusSeconds(1))
        assertTrue(expiresAt < OffsetDateTime.now().plusHours(3).plusSeconds(1))
    }

    @Test
    fun `two requests that arrive together create one attempt and send one email`() {
        val accounts = List(PARALLEL_ROUNDS) { round -> createAccount("juntos-$round@example.com") }

        accounts.forEach { account ->
            val statuses = together { forgotPassword(account.email).statusCode() }

            assertEquals(listOf(202, 202), statuses)
            assertEquals(1, attemptsOf(account))
        }

        accounts.forEach { account -> awaitMessages(account.email, RECOVERY_SUBJECT, 1) }
        awaitSentinel()
        accounts.forEach { account -> assertEquals(1, messagesTo(account.email).size) }
    }

    @Test
    fun `two uses of one token that arrive together set a single password`() {
        repeat(PARALLEL_ROUNDS) { round ->
            val account = createAccount("uso-duplo-$round@example.com")
            storeAttempt(account.id, "token-uso-duplo-$round")
            val passwords = ConcurrentLinkedQueue(listOf("PrimeiraNova1", "SegundaNova2"))
            val versionBefore = userRepository.findByEmail(account.email)!!.credentialsVersion

            val answers = together {
                val password = passwords.remove()
                password to recoverPassword("token-uso-duplo-$round", account.email, password)
            }

            val (accepted, refused) = answers.partition { (_, response) -> response.statusCode() == 204 }

            assertInvalidToken(refused.single().second)
            assertEquals(versionBefore + 1, userRepository.findByEmail(account.email)!!.credentialsVersion)
            assertTrue(passwordEncoder.matches(accepted.single().first, userRepository.findPasswordHashByEmail(account.email)))
        }
    }

    @Test
    fun `the 11th request from one address is refused whatever the email, and other addresses are not affected`() {
        val abuser = nextClientIp()

        repeat(10) { attempt -> assertEquals(202, forgotPassword("abuso-$attempt@example.com", abuser).statusCode()) }

        val refused = forgotPassword("abuso-11@example.com", abuser)

        assertEquals(429, refused.statusCode())
        assertTrue(refused.body().contains("\"error\":\"too_many_recovery_attempts\""), refused.body())
        assertEquals(202, forgotPassword("abuso-11@example.com").statusCode())
    }

    @Test
    fun `nothing is stored while sending is off or the settings are incomplete, and the answer stays 202`() {
        val account = createAccount("sem-envio@example.com")
        assertTrue(recoveryEnabledInConfig())

        mailSettingsRepository.updateEnabled(false)
        assertFalse(recoveryEnabledInConfig())
        assertEquals(202, forgotPassword(account.email).statusCode())

        mailSettingsRepository.updateEnabled(true)
        dsl.update(MAIL_SETTINGS).setNull(MAIL_SETTINGS.PUBLIC_URL).execute()
        assertFalse(recoveryEnabledInConfig())
        assertEquals(202, forgotPassword(account.email).statusCode())

        assertEquals(0, attemptsOf(account))
    }

    @Test
    fun `the raw token is in neither the database nor the logs`() {
        val account = createAccount("segredo@example.com")
        val records = ConcurrentLinkedQueue<String>()
        val appender = object : AppenderBase<ILoggingEvent>() {
            override fun append(event: ILoggingEvent) {
                records.add("${event.loggerName} ${event.formattedMessage} ${event.throwableProxy?.message.orEmpty()}")
            }
        }
        val rootLogger = LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME) as Logger
        val loggers = LOGGERS_AT_TRACE.map { name -> LoggerFactory.getLogger(name) as Logger }
        val levels = loggers.map { logger -> logger.level }

        appender.start()
        rootLogger.addAppender(appender)
        loggers.forEach { logger -> logger.level = Level.TRACE }

        val token = try {
            val link = requestLink(account.email)
            recoverPassword(link.token, link.email, "invalida")
            assertEquals(204, recoverPassword(link.token, link.email).statusCode())
            assertInvalidToken(recoverPassword(link.token, link.email))
            awaitMessages(account.email, CHANGED_SUBJECT, 1)
            link.token
        } finally {
            loggers.zip(levels).forEach { (logger, level) -> logger.level = level }
            rootLogger.detachAppender(appender)
        }

        val storedHash = dsl.select(PASSWORD_RECOVERY_ATTEMPTS.TOKEN_HASH)
            .from(PASSWORD_RECOVERY_ATTEMPTS)
            .where(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(account.id))
            .fetchSingle(PASSWORD_RECOVERY_ATTEMPTS.TOKEN_HASH)

        assertEquals(43, token.length)
        assertEquals(SecureTokens.hashOf(token), storedHash)
        assertTrue(records.any { record -> record.contains("RecoverPasswordRequest(email=") })
        assertTrue(records.any { record -> record.contains("PASSWORD_RECOVERY_ATTEMPTS", ignoreCase = true) })
        assertEquals(emptyList(), records.filter { record -> record.contains(token) })
    }

    private fun createAccount(email: String): Account {
        val user = userRepository.createLocalUser("Maria", email, passwordEncoder.encode(OLD_PASSWORD)!!)
        val secret = totpService.generateSecret()

        userRepository.enableTotp(user.id, secret)
        dsl.update(USERS).set(USERS.STATUS, CurrentUser.Status.APPROVED.name).where(USERS.ID.eq(user.id)).execute()

        return Account(user.id, email, secret)
    }

    private fun storeAttempt(userId: Long, token: String) {
        dsl.insertInto(PASSWORD_RECOVERY_ATTEMPTS)
            .set(PASSWORD_RECOVERY_ATTEMPTS.USER_ID, userId)
            .set(PASSWORD_RECOVERY_ATTEMPTS.TOKEN_HASH, SecureTokens.hashOf(token))
            .set(PASSWORD_RECOVERY_ATTEMPTS.EXPIRES_AT, OffsetDateTime.now().plusHours(3))
            .execute()
    }

    private fun attemptsOf(account: Account): Int =
        dsl.fetchCount(PASSWORD_RECOVERY_ATTEMPTS, PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(account.id))

    private fun ageAttempts(account: Account, minutes: Long) {
        dsl.selectFrom(PASSWORD_RECOVERY_ATTEMPTS)
            .where(PASSWORD_RECOVERY_ATTEMPTS.USER_ID.eq(account.id))
            .fetch()
            .forEach { attempt ->
                dsl.update(PASSWORD_RECOVERY_ATTEMPTS)
                    .set(PASSWORD_RECOVERY_ATTEMPTS.CREATED_AT, attempt.createdAt!!.minusMinutes(minutes))
                    .where(PASSWORD_RECOVERY_ATTEMPTS.ID.eq(attempt.id))
                    .execute()
            }
    }

    private fun requestLink(email: String, recipient: String = email): RecoveryLink {
        val previousCount = messagesTo(recipient, RECOVERY_SUBJECT).size

        assertEquals(202, forgotPassword(email).statusCode())

        return linkIn(awaitMessages(recipient, RECOVERY_SUBJECT, previousCount + 1).last())
    }

    private fun forgotPassword(email: String, clientIp: String = nextClientIp()): HttpResponse<String> =
        post("forgot-password", """{"email":"$email"}""", clientIp)

    private fun recoverPassword(token: String, email: String, password: String = NEW_PASSWORD): HttpResponse<String> =
        post("recover-password", """{"token":"$token","email":"$email","password":"$password"}""")

    private fun login(account: Account, password: String, clientIp: String = nextClientIp()): HttpResponse<String> {
        val code = DefaultCodeGenerator().generate(account.totpSecret, System.currentTimeMillis() / 1000L / 30L)
        return post("login", """{"email":"${account.email}","password":"$password","totpCode":"$code"}""", clientIp)
    }

    private fun post(path: String, body: String, clientIp: String = nextClientIp()): HttpResponse<String> =
        httpClient.send(
            requestTo("auth/$path")
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", clientIp)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    private fun profileStatus(session: String): Int =
        httpClient.send(requestTo("profile").header("Cookie", session).build(), HttpResponse.BodyHandlers.discarding()).statusCode()

    private fun recoveryEnabledInConfig(): Boolean =
        httpClient.send(requestTo("auth/config").build(), HttpResponse.BodyHandlers.ofString())
            .body()
            .contains("\"passwordRecoveryEnabled\":true")

    private fun requestTo(path: String): HttpRequest.Builder =
        HttpRequest.newBuilder(URI("http://localhost:$port/private/v1/$path"))

    private fun sessionOf(response: HttpResponse<String>): String {
        assertEquals(200, response.statusCode())
        return response.headers().firstValue("Set-Cookie").orElseThrow().substringBefore(";")
    }

    private fun <T> together(action: () -> T): List<T> {
        val barrier = CyclicBarrier(2)

        return Executors.newFixedThreadPool(2).use { executor ->
            List(2) {
                executor.submit<T> {
                    barrier.await()
                    action()
                }
            }.map { future -> future.get() }
        }
    }

    private fun answerOf(response: HttpResponse<String>) = Answer(
        status = response.statusCode(),
        headers = response.headers().map().filterKeys { name -> name != "date" },
        body = response.body(),
    )

    private fun assertInvalidToken(response: HttpResponse<String>) {
        assertEquals(400, response.statusCode())
        assertTrue(response.body().contains("\"error\":\"invalid_token\""), response.body())
    }

    private fun messagesTo(recipient: String, subject: String? = null): List<MimeMessage> =
        greenMail.receivedMessages.filter { message ->
            message.allRecipients.single().toString() == recipient && (subject == null || message.subject == subject)
        }

    private fun awaitMessages(recipient: String, subject: String, count: Int): List<MimeMessage> {
        await().atMost(WAIT).until { messagesTo(recipient, subject).size >= count }
        return messagesTo(recipient, subject)
    }

    private fun awaitSentinel() {
        val recipient = "sentinela-${UUID.randomUUID()}@example.com"

        applicationEventPublisher.publishEvent(
            MailRequested(MailMessage(to = listOf(recipient), subject = SENTINEL_SUBJECT, templateName = "test"))
        )

        awaitMessages(recipient, SENTINEL_SUBJECT, 1)
    }

    private fun linkIn(message: MimeMessage): RecoveryLink {
        val (plainText, html) = partsOf(message)
        val url = assertNotNull(RECOVERY_LINK.find(plainText), plainText).value
        val (token, email) = url.substringAfter("?").split("&").map { parameter ->
            URLDecoder.decode(parameter.substringAfter("="), Charsets.UTF_8)
        }

        assertTrue(html.contains("href=\"${url.replace("&", "&amp;")}\""), html)

        return RecoveryLink(url, token, email)
    }

    private fun partsOf(message: MimeMessage): Pair<String, String> {
        val bodyParts = generateSequence(listOf(message.content)) { contents ->
            contents.filterIsInstance<MimeMultipart>()
                .flatMap { multipart -> (0 until multipart.count).map { index -> multipart.getBodyPart(index) } }
                .map { bodyPart -> bodyPart.content }
                .ifEmpty { null }
        }.flatten().filterIsInstance<String>().toList()

        val plainText = bodyParts.first { !it.contains("<html") }.replace(WHITESPACE, " ")

        return plainText to bodyParts.first { it.contains("<html") }
    }

    private fun serverUpdate() = MailServerUpdate(
        host = "localhost",
        port = greenMail.smtp.port,
        security = MailSecurity.NONE,
        username = null,
        passwordCiphertext = null,
        fromAddress = "investlog@example.com",
        fromName = null,
        publicUrl = PUBLIC_URL,
    )

    private data class Account(val id: Long, val email: String, val totpSecret: String)

    private data class RecoveryLink(val url: String, val token: String, val email: String)

    private data class Answer(val status: Int, val headers: Map<String, List<String>>, val body: String)

    companion object {
        private const val OLD_PASSWORD = "Senha123"
        private const val NEW_PASSWORD = "NovaSenha456"
        private const val PUBLIC_URL = "https://investlog.example.com"
        private const val RECOVERY_SUBJECT = "Redefina sua senha do InvestLog"
        private const val CHANGED_SUBJECT = "Sua senha do InvestLog foi alterada"
        private const val SENTINEL_SUBJECT = "Sentinela"
        private const val PARALLEL_ROUNDS = 5
        private val WAIT = Duration.ofSeconds(10)
        private val RECOVERY_LINK = Regex("https://\\S+/recover-password\\?token=\\S+")
        private val CHANGED_AT = Regex("Quando \\d{2}/\\d{2}/\\d{4} às \\d{2}:\\d{2}")
        private val TIMESTAMP = Regex("\"timestamp\":\"[^\"]+\"")
        private val WHITESPACE = Regex("\\s+")
        private val LOGGERS_AT_TRACE = listOf("br.com.investlog", "org.springframework", "org.jooq")
        private val clientIpCount = AtomicInteger()

        private val greenMail = GreenMail(ServerSetupTest.SMTP.dynamicPort()).apply { start() }

        private fun nextClientIp(): String = clientIpCount.incrementAndGet().let { count -> "198.18.${count / 250}.${count % 250 + 1}" }

        @JvmStatic
        @AfterAll
        fun stopGreenMail() {
            greenMail.stop()
        }
    }
}
