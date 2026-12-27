package br.com.investlog.server

import br.com.investlog.server.config.InvestlogConfigurations
import br.com.investlog.server.mail.repositories.MailServerUpdate
import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.rest.payloads.MailSecurity
import br.com.investlog.server.notifications.services.PerformanceReportKind
import br.com.investlog.server.notifications.services.ReportPeriod
import dev.samstevens.totp.code.DefaultCodeGenerator
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import org.jooq.DSLContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.LocalDate

fun assertAmount(expected: String, actual: BigDecimal?) {
    assertEquals(0, BigDecimal(expected).compareTo(actual), "expected $expected but was $actual")
}

fun assertAmountAtScale8(expected: String, actual: Any?) {
    assertNotNull(actual)
    assertEquals(
        BigDecimal(expected).setScale(8, RoundingMode.HALF_UP),
        BigDecimal(actual.toString()).setScale(8, RoundingMode.HALF_UP),
    )
}

fun cents(value: BigDecimal): BigDecimal = value.setScale(2, RoundingMode.HALF_UP)

fun currentTotpCode(secret: String): String =
    DefaultCodeGenerator().generate(secret, System.currentTimeMillis() / 1000L / 30L)

fun classpathResource(path: String): String =
    BaseIntegrationTest::class.java.classLoader.getResource(path)!!.readText()

fun period(kind: PerformanceReportKind, startDate: String, endDate: String) =
    ReportPeriod(kind, LocalDate.parse(startDate), LocalDate.parse(endDate))

fun DSLContext.executeResource(path: String) {
    execute(classpathResource(path))
}

fun lockoutConfigurations(
    totp: InvestlogConfigurations.Security.Totp,
    login: InvestlogConfigurations.Security.Login,
) = InvestlogConfigurations(
    demoMode = InvestlogConfigurations.DemoMode(enabled = false),
    security = InvestlogConfigurations.Security(
        adminDefaultPassword = "admin",
        totp = totp,
        login = login,
        trustedDevice = InvestlogConfigurations.Security.TrustedDevice(expiry = Duration.ofDays(30)),
    ),
    googleAuth = InvestlogConfigurations.GoogleAuth(enabled = false, clientId = "", clientSecret = "", clientBaseUrl = ""),
    brApi = InvestlogConfigurations.BrApi(baseUrl = "", token = ""),
    coinGecko = InvestlogConfigurations.CoinGecko(baseUrl = "", apiKey = "", apiKeyHeader = ""),
    awesomeApi = InvestlogConfigurations.AwesomeApi(baseUrl = ""),
)

fun textPartsOf(message: MimeMessage): List<String> = generateSequence(listOf(message.content)) { contents ->
    contents.filterIsInstance<MimeMultipart>()
        .flatMap { multipart -> (0 until multipart.count).map { index -> multipart.getBodyPart(index).content } }
        .ifEmpty { null }
}.flatten().filterIsInstance<String>().toList()

fun htmlOf(message: MimeMessage): String = textPartsOf(message).first { content -> content.contains("<html") }

fun MailSettingsRepository.pointAtLocalServer(port: Int) {
    updateServer(
        MailServerUpdate(
            host = "localhost",
            port = port,
            security = MailSecurity.NONE,
            username = null,
            passwordCiphertext = null,
            fromAddress = "investlog@example.com",
            fromName = null,
            publicUrl = "https://investlog.example.com",
        ),
    )
}
