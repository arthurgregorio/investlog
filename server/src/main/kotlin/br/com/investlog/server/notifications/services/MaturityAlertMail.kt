package br.com.investlog.server.notifications.services

import br.com.investlog.server.mail.services.MailMessage
import br.com.investlog.server.notifications.repositories.MaturingFund
import br.com.investlog.server.notifications.repositories.NotificationRecipient
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object MaturityAlertMail {

    const val TEMPLATE_NAME = "fund-maturity"

    private const val BADGE_LENGTH = 4
    private const val MISSING_VALUE = "—"
    private val MATURITY_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun messageFor(recipient: NotificationRecipient, funds: List<MaturingFund>, today: LocalDate): MailMessage {
        val daysBefore = recipient.preferences.maturityAlertDaysBefore
        val todayCount = funds.count { fund -> fund.maturityDate == today }
        val title = titleFor(todayCount, funds.size - todayCount, daysBefore)

        return MailMessage(
            to = listOf(recipient.email),
            subject = title,
            templateName = TEMPLATE_NAME,
            variables = mapOf(
                "title" to title,
                "lines" to funds.map { fund -> lineFor(fund, today, daysBefore) },
            ),
            accentColor = recipient.accentColor,
        )
    }

    fun titleFor(todayCount: Int, upcomingCount: Int, daysBefore: Int): String {
        val upcoming = "${verbFor(upcomingCount)} ${inDays(daysBefore)}"

        return when {
            todayCount == 0 -> "${fundsLabel(upcomingCount)} $upcoming"
            upcomingCount == 0 -> "${fundsLabel(todayCount)} ${verbFor(todayCount)} hoje"
            else -> "${fundsLabel(todayCount)} ${verbFor(todayCount)} hoje e $upcomingCount $upcoming"
        }
    }

    private fun lineFor(fund: MaturingFund, today: LocalDate, daysBefore: Int): MaturityAlertLine {
        val maturesToday = fund.maturityDate == today

        return MaturityAlertLine(
            badge = fund.name.take(BADGE_LENGTH).trim(),
            title = fund.name,
            subtitle = "Fundos · ${fund.walletName}",
            currentValue = fund.currentValue?.let { value -> PerformanceReportView.money(value, fund.walletCurrency) } ?: MISSING_VALUE,
            maturityDate = fund.maturityDate.format(MATURITY_DATE_FORMAT),
            daysToMaturity = if (maturesToday) "hoje" else inDays(daysBefore),
            maturesToday = maturesToday,
        )
    }

    private fun fundsLabel(count: Int): String = if (count == 1) "1 fundo" else "$count fundos"

    private fun verbFor(count: Int): String = if (count == 1) "vence" else "vencem"

    private fun inDays(days: Int): String = if (days == 1) "em 1 dia" else "em $days dias"
}
