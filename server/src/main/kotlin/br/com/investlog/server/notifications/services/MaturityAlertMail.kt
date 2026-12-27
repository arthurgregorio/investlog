package br.com.investlog.server.notifications.services

import br.com.investlog.server.mail.services.MailMessage
import br.com.investlog.server.notifications.repositories.MaturingFund
import br.com.investlog.server.notifications.repositories.NotificationRecipient
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

object MaturityAlertMail {

    const val TEMPLATE_NAME = "fund-maturity"

    private const val BADGE_LENGTH = 4
    private const val MISSING_VALUE = "—"
    private val MATURITY_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun messageFor(recipient: NotificationRecipient, funds: List<MaturingFund>, today: LocalDate): MailMessage {
        val todayCount = funds.count { fund -> fund.maturityDate == today }
        val upcomingDays = funds.filter { fund -> fund.maturityDate != today }.map { fund -> daysBetween(today, fund) }.distinct()
        val title = titleFor(
            todayCount = todayCount,
            upcomingCount = funds.size - todayCount,
            daysBefore = upcomingDays.maxOrNull() ?: recipient.preferences.maturityAlertDaysBefore,
            upTo = upcomingDays.size > 1,
        )

        return MailMessage(
            to = listOf(recipient.email),
            subject = title,
            templateName = TEMPLATE_NAME,
            variables = mapOf(
                "title" to title,
                "lines" to funds.map { fund -> lineFor(fund, today) },
            ),
            accentColor = recipient.accentColor,
        )
    }

    fun titleFor(todayCount: Int, upcomingCount: Int, daysBefore: Int, upTo: Boolean = false): String {
        val deadline = if (upTo) "em até ${daysLabel(daysBefore)}" else inDays(daysBefore)
        val upcoming = "${verbFor(upcomingCount)} $deadline"

        return when {
            todayCount == 0 -> "${fundsLabel(upcomingCount)} $upcoming"
            upcomingCount == 0 -> "${fundsLabel(todayCount)} ${verbFor(todayCount)} hoje"
            else -> "${fundsLabel(todayCount)} ${verbFor(todayCount)} hoje e $upcomingCount $upcoming"
        }
    }

    private fun lineFor(fund: MaturingFund, today: LocalDate): MaturityAlertLine {
        val maturesToday = fund.maturityDate == today

        return MaturityAlertLine(
            badge = fund.name.take(BADGE_LENGTH).trim(),
            title = fund.name,
            subtitle = "Fundos · ${fund.walletName}",
            currentValue = fund.currentValue?.let { value -> PerformanceReportView.money(value, fund.walletCurrency) } ?: MISSING_VALUE,
            maturityDate = fund.maturityDate.format(MATURITY_DATE_FORMAT),
            daysToMaturity = if (maturesToday) "hoje" else inDays(daysBetween(today, fund)),
            maturesToday = maturesToday,
        )
    }

    private fun fundsLabel(count: Int): String = if (count == 1) "1 fundo" else "$count fundos"

    private fun verbFor(count: Int): String = if (count == 1) "vence" else "vencem"

    private fun daysBetween(today: LocalDate, fund: MaturingFund): Int = ChronoUnit.DAYS.between(today, fund.maturityDate).toInt()

    private fun inDays(days: Int): String = "em ${daysLabel(days)}"

    private fun daysLabel(days: Int): String = if (days == 1) "1 dia" else "$days dias"
}
