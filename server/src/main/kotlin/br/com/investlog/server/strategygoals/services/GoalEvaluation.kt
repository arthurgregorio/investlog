package br.com.investlog.server.strategygoals.services

import java.math.BigDecimal
import java.time.YearMonth

data class GoalEvaluation(
    val currentValue: BigDecimal,
    val percentage: BigDecimal,
    val status: GoalStatus,
    val requiredAmount: BigDecimal? = null,
    val coveredMonths: BigDecimal? = null,
    val missingMonths: BigDecimal? = null,
    val missingAmount: BigDecimal? = null,
    val forecastMonth: YearMonth? = null,
    val plannedMonth: YearMonth? = null,
    val plannedToday: BigDecimal? = null,
)
