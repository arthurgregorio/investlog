package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.shared.utils.SAO_PAULO
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate

@Component
class GoalCalendar(private val clock: Clock) {

    fun today(): LocalDate = LocalDate.now(clock.withZone(SAO_PAULO))
}
