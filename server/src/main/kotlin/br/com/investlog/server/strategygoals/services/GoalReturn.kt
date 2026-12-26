package br.com.investlog.server.strategygoals.services

import java.math.BigDecimal
import java.time.LocalDate

data class GoalReturn(
    val nominal: BigDecimal,
    val inflation: BigDecimal,
    val real: BigDecimal,
    val since: LocalDate,
)
