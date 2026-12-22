package br.com.investlog.server.notifications.services

import br.com.investlog.server.mail.repositories.MailSettingsRepository
import br.com.investlog.server.mail.services.MailSender
import br.com.investlog.server.notifications.repositories.MaturingFundRepository
import br.com.investlog.server.notifications.repositories.NotificationDeliveryKind
import br.com.investlog.server.notifications.repositories.NotificationDeliveryRepository
import br.com.investlog.server.notifications.repositories.NotificationRecipient
import br.com.investlog.server.shared.security.DemoModeGuard
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate

@Service
@Transactional(readOnly = true)
class MaturityAlertService(
    private val maturingFundRepository: MaturingFundRepository,
    private val notificationDeliveryRepository: NotificationDeliveryRepository,
    private val mailSettingsRepository: MailSettingsRepository,
    private val demoModeGuard: DemoModeGuard,
    private val mailSender: MailSender,
) {

    @Transactional
    fun check(recipient: NotificationRecipient, today: LocalDate) {
        val upcomingDate = today.plusDays(recipient.preferences.maturityAlertDaysBefore.toLong())
        val funds = maturingFundRepository.findActiveMaturingOn(recipient.id, listOf(today, upcomingDate))

        val shouldSend = funds.isNotEmpty() &&
            !demoModeGuard.isDemoMode() &&
            mailSettingsRepository.isConfiguredAndEnabled() &&
            notificationDeliveryRepository.claim(recipient.id, NotificationDeliveryKind.MATURITY_ALERT, today)

        if (shouldSend) {
            mailSender.send(MaturityAlertMail.messageFor(recipient, funds, today))
        }
    }
}
