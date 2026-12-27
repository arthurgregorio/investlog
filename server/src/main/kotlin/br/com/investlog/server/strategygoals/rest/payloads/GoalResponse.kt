package br.com.investlog.server.strategygoals.rest.payloads

import br.com.investlog.server.jooq.finances.enums.GoalType
import java.math.BigDecimal
import java.time.LocalDate

data class GoalResponse(
    val type: GoalType,
    val targetAmount: BigDecimal?,
    val monthlyIncome: BigDecimal?,
    val incomeYield: BigDecimal?,
    val monthlyCost: BigDecimal?,
    val coverageMonths: Int?,
    val monthlyContribution: BigDecimal?,
    val realReturn: BigDecimal?,
    val startDate: LocalDate?,
    val anchorDate: LocalDate?,
    val startValue: BigDecimal?,
)
