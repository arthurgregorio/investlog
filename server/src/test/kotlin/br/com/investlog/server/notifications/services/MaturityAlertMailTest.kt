package br.com.investlog.server.notifications.services

import br.com.investlog.server.notifications.repositories.MaturingFund
import br.com.investlog.server.notifications.repositories.NotificationPreferences
import br.com.investlog.server.notifications.repositories.NotificationRecipient
import br.com.investlog.server.profile.rest.payloads.AccentColor
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class MaturityAlertMailTest {

    @Test
    fun `the title has singular, plural and single-group forms`() {
        assertEquals("1 fundo vence hoje e 2 vencem em 30 dias", MaturityAlertMail.titleFor(todayCount = 1, upcomingCount = 2, daysBefore = 30))
        assertEquals("2 fundos vencem hoje e 1 vence em 1 dia", MaturityAlertMail.titleFor(todayCount = 2, upcomingCount = 1, daysBefore = 1))
        assertEquals("1 fundo vence hoje", MaturityAlertMail.titleFor(todayCount = 1, upcomingCount = 0, daysBefore = 30))
        assertEquals("3 fundos vencem hoje", MaturityAlertMail.titleFor(todayCount = 3, upcomingCount = 0, daysBefore = 30))
        assertEquals("1 fundo vence em 30 dias", MaturityAlertMail.titleFor(todayCount = 0, upcomingCount = 1, daysBefore = 30))
        assertEquals("2 fundos vencem em 15 dias", MaturityAlertMail.titleFor(todayCount = 0, upcomingCount = 2, daysBefore = 15))
        assertEquals(
            "2 fundos vencem em até 30 dias",
            MaturityAlertMail.titleFor(todayCount = 0, upcomingCount = 2, daysBefore = 30, upTo = true),
        )
    }

    @Test
    fun `the subject repeats the title and the message carries the recipient accent color`() {
        val message = MaturityAlertMail.messageFor(recipient, listOf(fund(maturityDate = TODAY)), TODAY)

        assertEquals("1 fundo vence hoje", message.subject)
        assertEquals(message.subject, message.variables["title"])
        assertEquals(listOf("maria@example.com"), message.to)
        assertEquals(AccentColor.INDIGO, message.accentColor)
    }

    @Test
    fun `each line has the wallet, the value in the wallet currency and the full date`() {
        val message = MaturityAlertMail.messageFor(
            recipient,
            listOf(
                fund(name = "LCA 96% CDI", currentValue = BigDecimal("8420"), maturityDate = TODAY),
                fund(name = "Debênture Copasa", currency = "USD", currentValue = BigDecimal("6210.5"), maturityDate = TODAY.plusDays(30)),
                fund(name = "CDB", currentValue = null, maturityDate = TODAY.plusDays(30)),
            ),
            TODAY,
        )

        assertEquals(
            listOf(
                MaturityAlertLine("LCA", "LCA 96% CDI", "Fundos · Renda Fixa", "R$ 8.420,00", "21/12/2026", "hoje", true),
                MaturityAlertLine("Debê", "Debênture Copasa", "Fundos · Renda Fixa", "US$ 6.210,50", "20/01/2027", "em 30 dias", false),
                MaturityAlertLine("CDB", "CDB", "Fundos · Renda Fixa", "—", "20/01/2027", "em 30 dias", false),
            ),
            message.variables["lines"],
        )
    }

    private fun fund(
        name: String = "LCA 96% CDI",
        currency: String = "BRL",
        currentValue: BigDecimal? = BigDecimal("1000.00"),
        maturityDate: LocalDate,
    ) = MaturingFund(
        name = name,
        walletName = "Renda Fixa",
        walletCurrency = currency,
        currentValue = currentValue,
        maturityDate = maturityDate,
    )

    companion object {
        private val TODAY: LocalDate = LocalDate.of(2026, 12, 21)

        private val recipient = NotificationRecipient(
            id = 1,
            name = "Maria",
            email = "maria@example.com",
            preferredCurrency = "BRL",
            accentColor = AccentColor.INDIGO,
            preferences = NotificationPreferences.DEFAULTS,
        )
    }
}
