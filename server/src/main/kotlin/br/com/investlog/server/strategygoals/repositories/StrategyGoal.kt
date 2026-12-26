package br.com.investlog.server.strategygoals.repositories

import br.com.investlog.server.jooq.finances.enums.GoalType
import java.math.BigDecimal
import java.time.LocalDate

data class StrategyGoal(
    val strategyId: Long,
    val type: GoalType,
    val targetAmount: BigDecimal? = null,
    val monthlyIncome: BigDecimal? = null,
    val incomeYield: BigDecimal? = null,
    val monthlyCost: BigDecimal? = null,
    val coverageMonths: Int? = null,
    val monthlyContribution: BigDecimal? = null,
    val realReturn: BigDecimal? = null,
    val startDate: LocalDate? = null,
    val anchorDate: LocalDate? = null,
    val startValue: BigDecimal? = null,
)
