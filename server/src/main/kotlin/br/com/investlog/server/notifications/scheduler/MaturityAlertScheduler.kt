package br.com.investlog.server.notifications.scheduler

import br.com.investlog.server.notifications.repositories.NotificationRecipientRepository
import br.com.investlog.server.notifications.services.MaturityAlertService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.ZoneId

private val logger = KotlinLogging.logger {}

@Component
class MaturityAlertScheduler(
    private val notificationRecipientRepository: NotificationRecipientRepository,
    private val maturityAlertService: MaturityAlertService,
    private val clock: Clock,
) {

    @Scheduled(cron = "0 0 8 * * *", zone = SCHEDULING_ZONE)
    fun checkMaturingFunds() {
        val today = clock.instant().atZone(ZoneId.of(SCHEDULING_ZONE)).toLocalDate()

        notificationRecipientRepository.findAll()
            .filter { recipient -> recipient.preferences.maturityAlertEnabled }
            .forEach { recipient ->
                runCatching { maturityAlertService.check(recipient, today) }
                    .onFailure { exception -> logger.error(exception) { "Fund maturity alert failed for user ${recipient.id}" } }
            }
    }

    companion object {
        private const val SCHEDULING_ZONE = "America/Sao_Paulo"
    }
}
