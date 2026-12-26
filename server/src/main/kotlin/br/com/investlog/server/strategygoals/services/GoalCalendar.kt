package br.com.investlog.server.strategygoals.services

import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

@Component
class GoalCalendar(private val clock: Clock) {

    fun today(): LocalDate = LocalDate.now(clock.withZone(SAO_PAULO))

    companion object {
        private val SAO_PAULO: ZoneId = ZoneId.of("America/Sao_Paulo")
    }
}
