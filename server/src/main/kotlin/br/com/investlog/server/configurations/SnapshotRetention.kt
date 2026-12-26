package br.com.investlog.server.configurations

import java.time.LocalDate

enum class SnapshotRetention(private val months: Long?) {
    TWO_MONTHS(2),
    SIX_MONTHS(6),
    ONE_YEAR(12),
    FOREVER(null);

    fun cutoffOn(today: LocalDate): LocalDate? = months?.let { today.withDayOfMonth(1).minusMonths(it) }
}
