package br.com.investlog.server.notifications

import br.com.investlog.server.IsolatedIntegrationTest
import br.com.investlog.server.expectDetail
import br.com.investlog.server.get
import br.com.investlog.server.mail.repositories.MailServerUpdate
import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.rest.payloads.MailSecurity
import br.com.investlog.server.notifications.rest.payloads.NotificationPreferencesResponse
import br.com.investlog.server.notifications.rest.payloads.PeriodicReportFrequency
import br.com.investlog.server.registerApproveAndLogin
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationPreferencesControllerTest : IsolatedIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var mailSettingsRepository: MailSettingsRepository

    @Test
    fun `a user without saved preferences reads the defaults`() {

        val response = findPreferences()

        assertEquals(PeriodicReportFrequency.DISABLED, response.periodicReportFrequency)
        assertTrue(response.monthEndReportEnabled)
        assertTrue(response.frozenAlertEnabled)
        assertEquals("1.00", response.frozenAlertMinimumGainPercentage.toPlainString())
        assertTrue(response.maturityAlertEnabled)
        assertEquals(30, response.maturityAlertDaysBefore)
        assertTrue(response.concentrationAlertEnabled)
        assertEquals("10.00", response.concentrationAlertLimitPercentage.toPlainString())
        assertFalse(response.emailConfigured)
    }

    @Test
    fun `saving the preferences returns and persists them`() {

        val saved = savePreferences(
            """{"periodicReportFrequency":"WEEKLY","monthEndReportEnabled":false,"frozenAlertEnabled":false,"frozenAlertMinimumGainPercentage":5,"maturityAlertEnabled":false,"maturityAlertDaysBefore":15,"concentrationAlertEnabled":false,"concentrationAlertLimitPercentage":25}"""
        )

        assertEquals(PeriodicReportFrequency.WEEKLY, saved.periodicReportFrequency)
        assertFalse(saved.monthEndReportEnabled)
        assertFalse(saved.frozenAlertEnabled)
        assertEquals("5.00", saved.frozenAlertMinimumGainPercentage.toPlainString())
        assertFalse(saved.maturityAlertEnabled)
        assertEquals(15, saved.maturityAlertDaysBefore)
        assertFalse(saved.concentrationAlertEnabled)
        assertEquals("25.00", saved.concentrationAlertLimitPercentage.toPlainString())
        assertEquals(saved, findPreferences())
    }

    @Test
    fun `saving again replaces the previous preferences`() {

        savePreferences(
            """{"periodicReportFrequency":"WEEKLY","monthEndReportEnabled":false,"frozenAlertEnabled":false,"frozenAlertMinimumGainPercentage":5,"maturityAlertEnabled":false,"maturityAlertDaysBefore":15,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}"""
        )

        savePreferences(
            """{"periodicReportFrequency":"DAILY","monthEndReportEnabled":true,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":0,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}"""
        )

        val response = findPreferences()

        assertEquals(PeriodicReportFrequency.DAILY, response.periodicReportFrequency)
        assertTrue(response.monthEndReportEnabled)
        assertTrue(response.frozenAlertEnabled)
        assertEquals(0, response.frozenAlertMinimumGainPercentage.compareTo(BigDecimal.ZERO))
        assertTrue(response.maturityAlertEnabled)
        assertEquals(30, response.maturityAlertDaysBefore)
    }

    @Test
    fun `the minimum gain accepts both ends of the range with two decimals`() {

        val highest = savePreferences(
            """{"periodicReportFrequency":"BIWEEKLY","monthEndReportEnabled":true,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":100.00,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}"""
        )

        assertEquals("100.00", highest.frozenAlertMinimumGainPercentage.toPlainString())

        val withTwoDecimals = savePreferences(
            """{"periodicReportFrequency":"BIWEEKLY","monthEndReportEnabled":true,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":2.35,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}"""
        )

        assertEquals("2.35", withTwoDecimals.frozenAlertMinimumGainPercentage.toPlainString())
    }

    @Test
    fun `a minimum gain below zero is rejected`() {
        rejectMinimumGain("-0.01", "frozenAlertMinimumGainPercentage deve estar entre 0 e 100")
    }

    @Test
    fun `a minimum gain above one hundred is rejected`() {
        rejectMinimumGain("100.01", "frozenAlertMinimumGainPercentage deve estar entre 0 e 100")
    }

    @Test
    fun `a minimum gain with three decimals is rejected`() {
        rejectMinimumGain("1.234", "frozenAlertMinimumGainPercentage deve ter no máximo duas casas decimais")
    }

    @Test
    fun `an unknown frequency is rejected`() {
        rejectUnknownFrequency()
    }

    @Test
    fun `a rejected request leaves the saved preferences untouched`() {

        saveBiweeklyPreferences()
        rejectMinimumGain("-0.01", "frozenAlertMinimumGainPercentage deve estar entre 0 e 100")
        rejectMinimumGain("100.01", "frozenAlertMinimumGainPercentage deve estar entre 0 e 100")
        rejectMinimumGain("1.234", "frozenAlertMinimumGainPercentage deve ter no máximo duas casas decimais")
        rejectUnknownFrequency()

        val response = findPreferences()

        assertEquals(PeriodicReportFrequency.BIWEEKLY, response.periodicReportFrequency)
        assertEquals("2.35", response.frozenAlertMinimumGainPercentage.toPlainString())
    }

    @Test
    fun `a non-admin user reads and saves their own preferences without touching anyone else's`() {

        saveBiweeklyPreferences()

        val cookie = registerApproveAndLogin("notificacoes@example.com", "Senha123")

        restTestClient.get()
            .uri(PREFERENCES_URI)
            .header("Cookie", cookie)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.periodicReportFrequency").isEqualTo("DISABLED")

        restTestClient.put()
            .uri(PREFERENCES_URI)
            .header("Cookie", cookie)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"periodicReportFrequency":"DAILY","monthEndReportEnabled":false,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":3.5,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.periodicReportFrequency").isEqualTo("DAILY")
            .jsonPath("$.monthEndReportEnabled").isEqualTo(false)

        val adminPreferences = findPreferences()

        assertEquals(PeriodicReportFrequency.BIWEEKLY, adminPreferences.periodicReportFrequency)
        assertTrue(adminPreferences.monthEndReportEnabled)
        assertEquals("2.35", adminPreferences.frozenAlertMinimumGainPercentage.toPlainString())
    }

    @Test
    fun `emailConfigured follows the mail settings`() {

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

        assertFalse(findPreferences().emailConfigured)

        mailSettingsRepository.updateEnabled(true)

        assertTrue(findPreferences().emailConfigured)

        mailSettingsRepository.updateEnabled(false)

        assertFalse(findPreferences().emailConfigured)
    }

    @Test
    fun `the maturity reminder accepts both ends of the range`() {
        assertEquals(1, savePreferences(preferencesWithDaysBefore("1")).maturityAlertDaysBefore)
        assertEquals(365, savePreferences(preferencesWithDaysBefore("365")).maturityAlertDaysBefore)
    }

    @Test
    fun `a maturity reminder outside 1 to 365 days is rejected and keeps the saved value`() {

        savePreferences(preferencesWithDaysBefore("365"))

        for (daysBefore in listOf("-1", "0", "366")) {
            reject(preferencesWithDaysBefore(daysBefore), "maturityAlertDaysBefore deve estar entre 1 e 365")
        }

        assertEquals(365, findPreferences().maturityAlertDaysBefore)
    }

    @Test
    fun `the concentration limit accepts both ends of the range`() {
        assertEquals("1.00", savePreferences(preferencesWithLimit("1")).concentrationAlertLimitPercentage.toPlainString())
        assertEquals("100.00", savePreferences(preferencesWithLimit("100")).concentrationAlertLimitPercentage.toPlainString())
    }

    @Test
    fun `a concentration limit outside 1 to 100 or with three decimals is rejected and keeps the saved value`() {

        savePreferences(preferencesWithLimit("100"))

        for (limit in listOf("0", "0.99", "100.01")) {
            reject(preferencesWithLimit(limit), "concentrationAlertLimitPercentage deve estar entre 1 e 100")
        }
        reject(preferencesWithLimit("1.234"), "concentrationAlertLimitPercentage deve ter no máximo duas casas decimais")

        assertEquals("100.00", findPreferences().concentrationAlertLimitPercentage.toPlainString())
    }

    private fun preferencesWithLimit(limit: String): String =
        """{"periodicReportFrequency":"DAILY","monthEndReportEnabled":true,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":1,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":$limit}"""

    private fun saveBiweeklyPreferences() {
        savePreferences(
            """{"periodicReportFrequency":"BIWEEKLY","monthEndReportEnabled":true,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":2.35,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}"""
        )
    }

    private fun rejectUnknownFrequency() {
        restTestClient.put()
            .uri(PREFERENCES_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"periodicReportFrequency":"HOURLY","monthEndReportEnabled":true,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":1,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}""")
            .exchange()
            .expectStatus().isBadRequest()
            .expectDetail("Failed to read request")
    }

    private fun preferencesWithDaysBefore(daysBefore: String): String =
        """{"periodicReportFrequency":"DAILY","monthEndReportEnabled":true,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":1,"maturityAlertEnabled":true,"maturityAlertDaysBefore":$daysBefore,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}"""

    private fun findPreferences(): NotificationPreferencesResponse = get(PREFERENCES_URI)

    private fun savePreferences(body: String): NotificationPreferencesResponse =
        restTestClient.put()
            .uri(PREFERENCES_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isOk()
            .returnResult<NotificationPreferencesResponse>()
            .responseBody!!

    private fun rejectMinimumGain(minimumGain: String, message: String) = reject(
        """{"periodicReportFrequency":"DAILY","monthEndReportEnabled":true,"frozenAlertEnabled":true,"frozenAlertMinimumGainPercentage":$minimumGain,"maturityAlertEnabled":true,"maturityAlertDaysBefore":30,"concentrationAlertEnabled":true,"concentrationAlertLimitPercentage":10}""",
        message,
    )

    private fun reject(body: String, message: String) {
        val response = restTestClient.put()
            .uri(PREFERENCES_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .exchange()
            .expectStatus().isBadRequest()
            .returnResult<Map<String, Any?>>()
            .responseBody

        @Suppress("UNCHECKED_CAST")
        val errors = response?.get("errors") as List<String>
        assertTrue(errors.any { error -> error.contains(message) })
    }

    companion object {
        private const val PREFERENCES_URI = "/private/v1/profile/notifications"
    }
}
