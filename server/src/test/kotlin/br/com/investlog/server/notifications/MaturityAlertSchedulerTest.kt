package br.com.investlog.server.notifications

import br.com.investlog.server.config.testConfigurations
import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.mail.ScriptedSmtpServer
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.system.tables.references.NOTIFICATION_DELIVERIES
import br.com.investlog.server.jooq.system.tables.references.USERS
import br.com.investlog.server.mail.repositories.MailServerUpdate
import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.rest.payloads.MailSecurity
import br.com.investlog.server.mail.services.MailSender
import br.com.investlog.server.notifications.repositories.MaturingFundRepository
import br.com.investlog.server.notifications.repositories.NotificationDeliveryKind
import br.com.investlog.server.notifications.repositories.NotificationDeliveryRepository
import br.com.investlog.server.notifications.repositories.NotificationPreferences
import br.com.investlog.server.notifications.repositories.NotificationPreferencesRepository
import br.com.investlog.server.notifications.repositories.NotificationRecipient
import br.com.investlog.server.notifications.repositories.NotificationRecipientRepository
import br.com.investlog.server.notifications.scheduler.MaturityAlertScheduler
import br.com.investlog.server.notifications.services.MaturityAlertService
import br.com.investlog.server.shared.security.CurrentUser
import br.com.investlog.server.shared.security.DemoModeGuard
import br.com.investlog.server.shared.security.MutableClock
import br.com.investlog.server.shared.security.UserRepository
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import com.icegreen.greenmail.util.GreenMail
import com.icegreen.greenmail.util.ServerSetupTest
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import org.jooq.DSLContext
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import org.springframework.transaction.support.TransactionTemplate
import java.net.ServerSocket
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MaturityAlertSchedulerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var maturityAlertScheduler: MaturityAlertScheduler

    @Autowired
    lateinit var mailSettingsRepository: MailSettingsRepository

    @Autowired
    lateinit var notificationPreferencesRepository: NotificationPreferencesRepository

    @Autowired
    lateinit var notificationRecipientRepository: NotificationRecipientRepository

    @Autowired
    lateinit var notificationDeliveryRepository: NotificationDeliveryRepository

    @Autowired
    lateinit var maturingFundRepository: MaturingFundRepository

    @Autowired
    lateinit var demoModeGuard: DemoModeGuard

    @Autowired
    lateinit var mailSender: MailSender

    @Autowired
    lateinit var userRepository: UserRepository

    @Autowired
    lateinit var transactionTemplate: TransactionTemplate

    var administratorId: Long = 0
    lateinit var walletId: UUID
    lateinit var fundTypeId: UUID

    @BeforeAll
    fun setup() {
        mailSettingsRepository.updateServer(
            MailServerUpdate(
                host = "localhost",
                port = greenMail.smtp.port,
                security = MailSecurity.NONE,
                username = null,
                passwordCiphertext = null,
                fromAddress = "investlog@example.com",
                fromName = null,
                publicUrl = PUBLIC_URL,
            ),
        )

        administratorId = userRepository.findByEmail(ADMIN_EMAIL)!!.id
        fundTypeId = createHoldingType("Fundo Vencimento")
        walletId = createWallet("Renda Fixa")
    }

    @BeforeEach
    fun reset() {
        greenMail.purgeEmailFromAllMailboxes()
        dsl.deleteFrom(NOTIFICATION_DELIVERIES).execute()
        dsl.deleteFrom(FUND_HOLDINGS).execute()
        dsl.update(USERS).set(USERS.STATUS, CurrentUser.Status.BLOCKED.name).where(USERS.ID.ne(administratorId)).execute()
        notificationPreferencesRepository.save(administratorId, NotificationPreferences.DEFAULTS)
        mailSettingsRepository.updateEnabled(true)
    }

    @Test
    fun `the reminder runs every day at 08,00 in Sao Paulo`() {
        val schedule = MaturityAlertScheduler::class.java.getMethod("checkMaturingFunds").getAnnotation(Scheduled::class.java)

        assertEquals("0 0 8 * * *", schedule.cron)
        assertEquals("America/Sao_Paulo", schedule.zone)
    }

    @Test
    fun `a fund is emailed N days before its maturity and on the day, and on no day between or after`() {

        createFund("CDB 118% CDI", maturityDate = "2027-01-20")

        runAt("2026-12-20T08:00")
        assertTrue(greenMail.receivedMessages.isEmpty())

        runAt("2026-12-21T08:00")
        assertEquals("1 fundo vence em 30 dias", greenMail.receivedMessages.single().subject)

        runAt("2026-12-22T08:00")
        runAt("2027-01-19T08:00")
        assertEquals(1, greenMail.receivedMessages.size)

        runAt("2027-01-20T08:00")
        assertEquals(listOf("1 fundo vence em 30 dias", "1 fundo vence hoje"), greenMail.receivedMessages.map { message -> message.subject })

        runAt("2027-01-21T08:00")
        assertEquals(2, greenMail.receivedMessages.size)
    }

    @Test
    fun `the funds of today and of N days arrive in one email, today first, and a second run sends nothing`() {

        val otherWalletId = createWallet("Aposentadoria")
        createFund("Debênture Copasa", maturityDate = "2027-01-20", currentValue = "6210.00")
        createFund("CDB 118% CDI", maturityDate = "2027-01-20", currentValue = "10845.00")
        createFund("CDB 118% CDI", maturityDate = "2027-01-20", currentValue = "2000.00", walletId = otherWalletId)
        createFund("Tesouro Selic", maturityDate = "2026-12-21", currentValue = "8420.00")
        createFund("Fundo de outro dia", maturityDate = "2027-01-21")
        createFund("Fundo vencido", maturityDate = "2026-12-20")
        createFund("Fundo sem data", maturityDate = null)

        runAt("2026-12-21T08:00")
        runAt("2026-12-21T08:00")

        val message = greenMail.receivedMessages.single()
        val html = htmlOf(message)

        assertEquals(listOf(ADMIN_EMAIL), message.allRecipients.map { recipient -> recipient.toString() })
        assertEquals("1 fundo vence hoje e 3 vencem em 30 dias", message.subject)
        assertTrue(html.contains(">1 fundo vence hoje e 3 vencem em 30 dias</h1>"))
        assertEquals(
            listOf("Tesouro Selic", "CDB 118% CDI", "CDB 118% CDI", "Debênture Copasa"),
            Regex("""<b style="font-size: 14px[^>]*>([^<]*)</b>""").findAll(html).map { match -> match.groupValues[1] }.toList(),
        )
        assertTrue(html.indexOf("Fundos · Aposentadoria") < html.lastIndexOf("Fundos · Renda Fixa"))
        assertTrue(html.contains("R$ 8.420,00"))
        assertTrue(html.contains("R$ 10.845,00"))
        assertEquals(
            listOf("21/12/2026", "20/01/2027", "20/01/2027", "20/01/2027"),
            Regex("""<b>(\d{2}/\d{2}/\d{4})</b>""").findAll(html).map { match -> match.groupValues[1] }.toList(),
        )
        assertEquals(1, Regex(">hoje</span>").findAll(html).count())
        assertEquals(3, Regex(">em 30 dias</span>").findAll(html).count())
        assertTrue(html.contains("href=\"$PUBLIC_URL/investments?filter=FUNDS\""))
        assertTrue(html.contains("href=\"$PUBLIC_URL/notifications\""))
        assertFalse(claimToday())
    }

    @Test
    fun `the lead time is the one the user chose, and today is the date in Sao Paulo`() {

        notificationPreferencesRepository.save(administratorId, NotificationPreferences.DEFAULTS.copy(maturityAlertDaysBefore = 1))
        createFund("LCI de amanhã", maturityDate = "2026-12-22")
        createFund("LCI de 30 dias", maturityDate = "2027-01-20")

        runAt("2026-12-21T23:30")

        val message = greenMail.receivedMessages.single()

        assertEquals("1 fundo vence em 1 dia", message.subject)
        assertFalse(htmlOf(message).contains("LCI de 30 dias"))
    }

    @Test
    fun `nothing is sent with the reminder off`() {

        notificationPreferencesRepository.save(administratorId, NotificationPreferences.DEFAULTS.copy(maturityAlertEnabled = false))
        createFund("CDB 118% CDI", maturityDate = "2026-12-21")

        runAt("2026-12-21T08:00")

        assertNothingSentNorClaimed()
    }

    @Test
    fun `nothing is sent for a fully withdrawn fund`() {

        val fund = createFund("CDB 118% CDI", maturityDate = "2026-12-21", currentValue = "1000.00")

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${fund.id}/withdrawals")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"resultDate":"2026-12-20","amount":1000.00}""")
            .exchange()
            .expectStatus().isCreated()

        assertEquals(HoldingStatus.COMPLETED, dsl.selectFrom(FUND_HOLDINGS).fetchSingle().status)

        runAt("2026-12-21T08:00")

        assertNothingSentNorClaimed()
    }

    @Test
    fun `nothing is sent or claimed while email sending is off`() {

        createFund("CDB 118% CDI", maturityDate = "2026-12-21")
        mailSettingsRepository.updateEnabled(false)

        runAt("2026-12-21T08:00")

        assertNothingSentNorClaimed()
    }

    @Test
    fun `nothing is sent or claimed in demo mode`() {

        createFund("CDB 118% CDI", maturityDate = "2026-12-21")
        val demoModeService = MaturityAlertService(
            maturingFundRepository,
            notificationDeliveryRepository,
            mailSettingsRepository,
            DemoModeGuard(testConfigurations(demoModeEnabled = true)),
            mailSender,
            transactionTemplate,
        )

        runAt("2026-12-21T08:00", MaturityAlertScheduler(notificationRecipientRepository, demoModeService, clock))

        assertNothingSentNorClaimed()
    }

    @Test
    fun `each user only hears about their own funds, and one failing does not stop the others`() {

        val failingId = createUser("falha@example.com", CurrentUser.Status.APPROVED)
        val otherId = createUser("outra@example.com", CurrentUser.Status.APPROVED)
        val pendingId = createUser("pendente@example.com", CurrentUser.Status.PENDING)

        createFund("Fundo do administrador", maturityDate = "2026-12-21")

        for (userId in listOf(failingId, otherId, pendingId)) {
            val userWalletId = createWallet("Carteira $userId")
            createFund("Fundo do usuário $userId", maturityDate = "2026-12-21", walletId = userWalletId)
            dsl.update(WALLETS).set(WALLETS.USER_ID, userId).where(WALLETS.EXTERNAL_ID.eq(userWalletId)).execute()
        }

        val service = object : MaturityAlertService(
            maturingFundRepository,
            notificationDeliveryRepository,
            mailSettingsRepository,
            demoModeGuard,
            mailSender,
            transactionTemplate,
        ) {
            override fun check(recipient: NotificationRecipient, today: LocalDate) {
                check(recipient.id != failingId) { "Falha simulada" }
                super.check(recipient, today)
            }
        }

        runAt("2026-12-21T08:00", MaturityAlertScheduler(notificationRecipientRepository, service, clock))

        val htmlByRecipient = greenMail.receivedMessages.associate { message -> message.allRecipients.single().toString() to htmlOf(message) }

        assertEquals(setOf(ADMIN_EMAIL, "outra@example.com"), htmlByRecipient.keys)
        assertTrue(htmlByRecipient.getValue(ADMIN_EMAIL).contains("Fundo do administrador"))
        assertFalse(htmlByRecipient.getValue(ADMIN_EMAIL).contains("Fundo do usuário"))
        assertTrue(htmlByRecipient.getValue("outra@example.com").contains("Fundo do usuário $otherId"))
    }

    @Test
    fun `an alert that could not be delivered is sent once on the next run`() {

        createFund("CDB 118% CDI", maturityDate = "2026-12-21")

        ProbingSmtpServer(dataSource).use { smtpServer ->
            pointMailAt(smtpServer.port)

            runAt("2026-12-21T08:00")

            assertEquals(listOf(0), smtpServer.activeConnectionsPerConnection)
        }
        assertEquals(0, dsl.fetchCount(NOTIFICATION_DELIVERIES))

        pointMailAt(greenMail.smtp.port)
        runAt("2026-12-21T09:00")
        runAt("2026-12-21T10:00")

        assertEquals("1 fundo vence hoje", greenMail.receivedMessages.single().subject)
    }

    @Test
    fun `an alert the server read but never answered is not sent again`() {

        createFund("CDB 118% CDI", maturityDate = "2026-12-21")

        ScriptedSmtpServer(replyToBody = null).use { smtpServer ->
            pointMailAt(smtpServer.port)

            runAt("2026-12-21T08:00")
            runAt("2026-12-21T09:00")

            assertEquals(1, smtpServer.receivedBodies.size)
        }

        pointMailAt(greenMail.smtp.port)
    }

    @Test
    fun `a missed day is sent later only for the funds that have not matured, counting from today`() {

        createFund("Fundo que ainda vence", maturityDate = "2027-01-20")
        createFund("Fundo já vencido", maturityDate = "2026-12-21")
        pointMailAt(closedPort())

        runAt("2026-12-21T08:00")

        pointMailAt(greenMail.smtp.port)
        runAt("2026-12-22T08:00")
        runAt("2026-12-23T08:00")

        val message = greenMail.receivedMessages.single()

        assertEquals("1 fundo vence em 29 dias", message.subject)
        assertTrue(htmlOf(message).contains(">em 29 dias</span>"))
        assertFalse(htmlOf(message).contains("Fundo já vencido"))
    }

    @Test
    fun `funds of a missed day and of today with different deadlines share one email`() {

        createFund("Fundo atrasado", maturityDate = "2027-01-20")
        pointMailAt(closedPort())

        runAt("2026-12-21T08:00")

        pointMailAt(greenMail.smtp.port)
        createFund("Fundo do dia", maturityDate = "2027-01-21")
        runAt("2026-12-22T08:00")

        assertEquals("2 fundos vencem em até 30 dias", greenMail.receivedMessages.single().subject)
    }

    private fun closedPort(): Int = ServerSocket(0).use { socket -> socket.localPort }

    private fun pointMailAt(port: Int) {
        mailSettingsRepository.updateServer(
            MailServerUpdate(
                host = "localhost",
                port = port,
                security = MailSecurity.NONE,
                username = null,
                passwordCiphertext = null,
                fromAddress = "investlog@example.com",
                fromName = null,
                publicUrl = PUBLIC_URL,
            ),
        )
    }

    private fun runAt(saoPauloTime: String, scheduler: MaturityAlertScheduler = maturityAlertScheduler) {
        val target = LocalDateTime.parse(saoPauloTime).atZone(SAO_PAULO).toInstant()
        clock.advance(Duration.between(clock.instant(), target))
        scheduler.checkMaturingFunds()
    }

    private fun assertNothingSentNorClaimed() {
        assertTrue(greenMail.receivedMessages.isEmpty())
        assertTrue(claimToday())
    }

    private fun claimToday(): Boolean =
        notificationDeliveryRepository.claim(administratorId, NotificationDeliveryKind.MATURITY_ALERT, LocalDate.of(2026, 12, 21))

    private fun createUser(email: String, status: CurrentUser.Status): Long {
        val userId = userRepository.createLocalUser(name = email.substringBefore("@"), email = email, passwordHash = "hash").id

        dsl.update(USERS).set(USERS.STATUS, status.name).where(USERS.ID.eq(userId)).execute()

        return userId
    }

    private fun createWallet(name: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kind":"funds","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun createHoldingType(name: String): UUID = restTestClient.post()
        .uri("/private/v1/holding-types")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kinds":["FUNDS"]}""")
        .exchange()
        .returnResult<TypeResponse>()
        .responseBody!!
        .id

    private fun createFund(
        name: String,
        maturityDate: String?,
        currentValue: String = "1000.00",
        walletId: UUID = this.walletId,
    ): FundHoldingResponse {
        val fund = restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"$fundTypeId",
                  "name":"$name",
                  "currentValue":$currentValue,
                  "contribution":{"contributionDate":"2026-01-10","amount":1000.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()
            .returnResult<FundHoldingResponse>()
            .responseBody!!

        dsl.update(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.MATURITY_DATE, maturityDate?.let(LocalDate::parse))
            .where(FUND_HOLDINGS.EXTERNAL_ID.eq(fund.id))
            .execute()

        return fund
    }

    private fun htmlOf(message: MimeMessage): String =
        generateSequence(listOf(message.content)) { contents ->
            contents.filterIsInstance<MimeMultipart>()
                .flatMap { multipart -> (0 until multipart.count).map { index -> multipart.getBodyPart(index) } }
                .map { bodyPart -> bodyPart.content }
                .ifEmpty { null }
        }.flatten().filterIsInstance<String>().first { content -> content.contains("<html") }

    @TestConfiguration
    class FixedClockConfiguration {

        @Bean
        @Primary
        fun maturityAlertTestClock(): Clock = clock
    }

    companion object {
        private const val ADMIN_EMAIL = "admin@admin.com"
        private const val PUBLIC_URL = "https://investlog.example.com"
        private val SAO_PAULO: ZoneId = ZoneId.of("America/Sao_Paulo")

        private val clock = MutableClock(LocalDateTime.parse("2026-12-21T00:00").atZone(SAO_PAULO).toInstant())

        private val greenMail = GreenMail(ServerSetupTest.SMTP.dynamicPort()).apply { start() }

        @JvmStatic
        @AfterAll
        fun stopGreenMail() {
            greenMail.stop()
        }
    }
}
