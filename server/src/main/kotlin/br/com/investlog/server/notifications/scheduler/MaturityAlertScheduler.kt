package br.com.investlog.server.notifications.scheduler

import br.com.investlog.server.shared.utils.SAO_PAULO_ZONE_ID
import br.com.investlog.server.shared.utils.SAO_PAULO
import br.com.investlog.server.notifications.repositories.NotificationRecipientRepository
import br.com.investlog.server.notifications.services.MaturityAlertService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock

private val logger = KotlinLogging.logger {}

@Component
class MaturityAlertScheduler(
    private val notificationRecipientRepository: NotificationRecipientRepository,
    private val maturityAlertService: MaturityAlertService,
    private val clock: Clock,
) {

    @Scheduled(cron = "0 0 8 * * *", zone = SAO_PAULO_ZONE_ID)
    fun checkMaturingFunds() {
        val today = clock.instant().atZone(SAO_PAULO).toLocalDate()

        notificationRecipientRepository.findAll()
            .filter { recipient -> recipient.preferences.maturityAlertEnabled }
            .forEach { recipient ->
                runCatching { maturityAlertService.check(recipient, today) }
                    .onFailure { exception -> logger.error(exception) { "Fund maturity alert failed for user ${recipient.id}" } }
            }
    }
}
