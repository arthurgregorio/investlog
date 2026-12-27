package br.com.investlog.server.notifications.services

import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.services.MailSendOutcome
import br.com.investlog.server.mail.services.MailSender
import br.com.investlog.server.notifications.repositories.MaturingFund
import br.com.investlog.server.notifications.repositories.MaturingFundRepository
import br.com.investlog.server.notifications.repositories.NotificationDeliveryKind
import br.com.investlog.server.notifications.repositories.NotificationDeliveryRepository
import br.com.investlog.server.notifications.repositories.NotificationRecipient
import br.com.investlog.server.shared.security.DemoModeGuard
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDate

@Service
@Transactional(readOnly = true)
class MaturityAlertService(
    private val maturingFundRepository: MaturingFundRepository,
    private val notificationDeliveryRepository: NotificationDeliveryRepository,
    private val mailSettingsRepository: MailSettingsRepository,
    private val demoModeGuard: DemoModeGuard,
    private val mailSender: MailSender,
    private val transactionTemplate: TransactionTemplate,
) {

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun check(recipient: NotificationRecipient, today: LocalDate) {
        val alert = transactionTemplate.execute { claimAlert(recipient, today) } ?: return
        val outcome = mailSender.send(MaturityAlertMail.messageFor(recipient, alert.funds, today))

        if (outcome != MailSendOutcome.SENT) {
            transactionTemplate.executeWithoutResult {
                alert.days.forEach { day ->
                    notificationDeliveryRepository.release(recipient.id, NotificationDeliveryKind.MATURITY_ALERT, day)
                }
            }
        }
    }

    private fun claimAlert(recipient: NotificationRecipient, today: LocalDate): PendingAlert? {
        if (demoModeGuard.isDemoMode() || !mailSettingsRepository.isConfiguredAndEnabled()) return null

        val daysBefore = recipient.preferences.maturityAlertDaysBefore.toLong()

        val maturityDatesByDay = (DAYS_LOOKED_BACK - 1 downTo 0L)
            .map { daysAgo -> today.minusDays(daysAgo) }
            .associateWith { day -> listOf(day, day.plusDays(daysBefore)).filter { date -> !date.isBefore(today) } }
            .filter { (day, maturityDates) ->
                maturingFundRepository.findActiveMaturingOn(recipient.id, maturityDates).isNotEmpty() &&
                    notificationDeliveryRepository.claim(recipient.id, NotificationDeliveryKind.MATURITY_ALERT, day)
            }

        if (maturityDatesByDay.isEmpty()) return null

        val funds = maturingFundRepository.findActiveMaturingOn(recipient.id, maturityDatesByDay.values.flatten().distinct())

        return PendingAlert(maturityDatesByDay.keys, funds)
    }

    private data class PendingAlert(val days: Set<LocalDate>, val funds: List<MaturingFund>)

    companion object {
        private const val DAYS_LOOKED_BACK = 3L
    }
}
