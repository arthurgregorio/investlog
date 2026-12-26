package br.com.investlog.server.strategygoals.rest.payloads

import br.com.investlog.server.strategygoals.services.GoalStatus
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

data class GoalProgressResponse(
    val currentValue: BigDecimal,
    val percentage: BigDecimal,
    val status: GoalStatus,
    val requiredAmount: BigDecimal?,
    val averageMonthlyIncome: BigDecimal?,
    val coveredMonths: BigDecimal?,
    val missingMonths: BigDecimal?,
    val missingAmount: BigDecimal?,
    val forecastMonth: YearMonth?,
    val plannedMonth: YearMonth?,
    val plannedToday: BigDecimal?,
    val nominalReturn: BigDecimal?,
    val inflation: BigDecimal?,
    val realReturn: BigDecimal?,
    val returnSince: LocalDate?,
    val recording: Boolean,
    val firstRecordDate: LocalDate?,
    val ipca: IpcaStatusResponse,
    val actual: List<GoalPointResponse>,
    val planned: List<GoalPointResponse>,
    val projection: List<GoalPointResponse>,
)
