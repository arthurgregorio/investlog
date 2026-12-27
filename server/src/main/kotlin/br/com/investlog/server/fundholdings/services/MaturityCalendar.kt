package br.com.investlog.server.fundholdings.services

import org.springframework.stereotype.Component
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@Component
class MaturityCalendar(private val clock: Clock) {

    fun today(): LocalDate = LocalDate.ofInstant(clock.instant(), SAO_PAULO)

    fun daysTo(maturityDate: LocalDate?): Int? =
        maturityDate?.let { date -> ChronoUnit.DAYS.between(today(), date).toInt() }

    fun daysSince(date: LocalDate): Int = ChronoUnit.DAYS.between(date, today()).toInt()

    companion object {
        private val SAO_PAULO: ZoneId = ZoneId.of("America/Sao_Paulo")
    }
}
