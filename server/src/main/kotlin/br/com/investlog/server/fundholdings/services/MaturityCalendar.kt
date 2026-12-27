package br.com.investlog.server.fundholdings.services

import br.com.investlog.server.shared.utils.SAO_PAULO
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Component
class MaturityCalendar(private val clock: Clock) {

    fun today(): LocalDate = LocalDate.ofInstant(clock.instant(), SAO_PAULO)

    fun daysTo(maturityDate: LocalDate?): Int? =
        maturityDate?.let { date -> ChronoUnit.DAYS.between(today(), date).toInt() }

    fun daysSince(date: LocalDate): Int = ChronoUnit.DAYS.between(date, today()).toInt()
}
