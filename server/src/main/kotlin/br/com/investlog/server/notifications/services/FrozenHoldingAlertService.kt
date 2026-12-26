package br.com.investlog.server.notifications.services

import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.services.MailSendOutcome
import br.com.investlog.server.mail.services.MailSender
import br.com.investlog.server.notifications.repositories.FrozenHolding
import br.com.investlog.server.notifications.repositories.FrozenHoldingAlert
import br.com.investlog.server.notifications.repositories.FrozenHoldingAlertRepository
import br.com.investlog.server.notifications.repositories.NotificationDeliveryKind
import br.com.investlog.server.notifications.repositories.NotificationDeliveryRepository
import br.com.investlog.server.notifications.repositories.NotificationRecipient
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

@Service
@Transactional(readOnly = true)
class FrozenHoldingAlertService(
    private val frozenHoldingAlertRepository: FrozenHoldingAlertRepository,
    private val notificationDeliveryRepository: NotificationDeliveryRepository,
    private val mailSettingsRepository: MailSettingsRepository,
    private val mailSender: MailSender,
    private val transactionTemplate: TransactionTemplate,
) {

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun check(recipient: NotificationRecipient, now: ZonedDateTime) {
        val alert = transactionTemplate.execute { claimAlert(recipient, now) } ?: return
        val outcome = mailSender.send(FrozenHoldingAlertMail.messageFor(recipient, alert.greenHoldings))

        transactionTemplate.executeWithoutResult {
            if (outcome == MailSendOutcome.SENT) {
                markAlerted(recipient, alert, now)
            } else {
                notificationDeliveryRepository.release(recipient.id, NotificationDeliveryKind.FROZEN_ALERT, now.toLocalDate())
            }
        }
    }

    private fun claimAlert(recipient: NotificationRecipient, now: ZonedDateTime): PendingAlert? {
        val greenHoldings = refresh(recipient, now)

        val shouldSend = isWithinSendingWindow(now.toLocalTime()) &&
            greenHoldings.any { holding -> holding.alert!!.isNew } &&
            mailSettingsRepository.isConfiguredAndEnabled() &&
            notificationDeliveryRepository.claim(
                recipient.id,
                NotificationDeliveryKind.FROZEN_ALERT,
                now.toLocalDate(),
                now.toOffsetDateTime(),
            )

        return if (shouldSend) PendingAlert(greenHoldings) else null
    }

    private fun markAlerted(recipient: NotificationRecipient, alert: PendingAlert, now: ZonedDateTime) {
        alert.greenHoldings
            .filter { holding -> holding.alert!!.isNew }
            .forEach { holding ->
                frozenHoldingAlertRepository.save(recipient.id, holding, holding.alert!!.alerted(now.toOffsetDateTime()))
            }
    }

    private fun refresh(recipient: NotificationRecipient, now: ZonedDateTime): List<FrozenHolding> {
        val minimumGainPercentage = recipient.preferences.frozenAlertMinimumGainPercentage
        val holdings = frozenHoldingAlertRepository.findFrozenHoldings(recipient.id)
        val lastSentAt = notificationDeliveryRepository.findLatestSentAt(recipient.id, NotificationDeliveryKind.FROZEN_ALERT)

        frozenHoldingAlertRepository.deleteAllExcept(recipient.id, holdings)

        return holdings
            .map { holding ->
                val green = holding.isAboveMinimumGain(minimumGainPercentage)
                val alert = FrozenHoldingAlert.after(holding.alert, green, now.toOffsetDateTime()).includedIn(lastSentAt)

                if (alert != holding.alert) {
                    frozenHoldingAlertRepository.save(recipient.id, holding, alert)
                }

                holding.copy(alert = alert)
            }
            .filter { holding -> holding.alert!!.green }
    }

    private data class PendingAlert(val greenHoldings: List<FrozenHolding>)

    companion object {
        private val SENDING_WINDOW = LocalTime.of(8, 0)..LocalTime.of(22, 0)

        fun isWithinSendingWindow(time: LocalTime): Boolean = time.truncatedTo(ChronoUnit.MINUTES) in SENDING_WINDOW
    }
}
