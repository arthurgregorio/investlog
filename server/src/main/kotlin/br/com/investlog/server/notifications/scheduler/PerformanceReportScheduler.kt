package br.com.investlog.server.notifications.scheduler

import br.com.investlog.server.shared.utils.SAO_PAULO_ZONE_ID
import br.com.investlog.server.shared.utils.SAO_PAULO
import br.com.investlog.server.mail.services.MailMessage
import br.com.investlog.server.mail.services.MailSendOutcome
import br.com.investlog.server.mail.services.MailSender
import br.com.investlog.server.notifications.repositories.NotificationDeliveryRepository
import br.com.investlog.server.notifications.repositories.NotificationRecipient
import br.com.investlog.server.notifications.repositories.NotificationRecipientRepository
import br.com.investlog.server.notifications.services.PerformanceReportService
import br.com.investlog.server.notifications.services.PerformanceReportView
import br.com.investlog.server.notifications.services.ReportPeriod
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate

private val logger = KotlinLogging.logger {}

@Component
class PerformanceReportScheduler(
    private val notificationRecipientRepository: NotificationRecipientRepository,
    private val notificationDeliveryRepository: NotificationDeliveryRepository,
    private val performanceReportService: PerformanceReportService,
    private val mailSender: MailSender,
    private val clock: Clock,
) {

    @Scheduled(cron = "0 0 7 * * *", zone = SAO_PAULO_ZONE_ID)
    fun sendReports() {
        val today = LocalDate.now(clock.withZone(SAO_PAULO))
        val periods = (DAYS_LOOKED_BACK - 1 downTo 0L).flatMap { daysAgo -> ReportPeriod.dueOn(today.minusDays(daysAgo)) }
        val recipients = notificationRecipientRepository.findAll()

        for (period in periods) {
            recipients
                .filter { recipient -> period.kind.isWantedBy(recipient.preferences) }
                .forEach { recipient -> sendReport(recipient, period) }
        }
    }

    private fun sendReport(recipient: NotificationRecipient, period: ReportPeriod) {
        val deliveryKind = period.kind.deliveryKind

        if (!notificationDeliveryRepository.claim(recipient.id, deliveryKind, period.endDate)) {
            return
        }

        val outcome = try {
            send(recipient, period)
        } catch (exception: Exception) {
            logger.error(exception) { "Could not send $deliveryKind for user ${recipient.id} and period ending ${period.endDate}" }
            MailSendOutcome.FAILED
        }

        if (outcome != MailSendOutcome.SENT) {
            notificationDeliveryRepository.release(recipient.id, deliveryKind, period.endDate)
        }
    }

    private fun send(recipient: NotificationRecipient, period: ReportPeriod): MailSendOutcome {
        val report = performanceReportService.build(recipient, period)

        if (report == null) {
            logger.info { "Skipped ${period.kind.deliveryKind} for user ${recipient.id}: no wallet snapshot on ${period.endDate}" }
            return MailSendOutcome.SKIPPED
        }

        val view = PerformanceReportView.of(report)

        return mailSender.send(
            MailMessage(
                to = listOf(recipient.email),
                subject = view.subject,
                templateName = TEMPLATE_NAME,
                variables = mapOf("report" to view),
                accentColor = recipient.accentColor,
            )
        )
    }

    companion object {
        private const val TEMPLATE_NAME = "performance-report"
        private const val DAYS_LOOKED_BACK = 3L
    }
}
