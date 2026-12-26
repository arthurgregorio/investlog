package br.com.investlog.server.strategygoals.rest.payloads

import br.com.investlog.server.jooq.finances.enums.GoalType
import br.com.investlog.server.strategygoals.services.GoalStatus
import java.math.BigDecimal
import java.time.YearMonth
import java.util.UUID

data class GoalSummaryResponse(
    val strategyId: UUID,
    val type: GoalType,
    val percentage: BigDecimal,
    val status: GoalStatus,
    val currentValue: BigDecimal,
    val targetAmount: BigDecimal?,
    val requiredAmount: BigDecimal?,
    val monthlyIncome: BigDecimal?,
    val coveredMonths: BigDecimal?,
    val coverageMonths: Int?,
    val missingMonths: BigDecimal?,
    val forecastMonth: YearMonth?,
)
