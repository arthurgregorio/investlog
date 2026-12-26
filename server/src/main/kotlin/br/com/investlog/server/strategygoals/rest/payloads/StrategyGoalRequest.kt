package br.com.investlog.server.strategygoals.rest.payloads

import br.com.investlog.server.jooq.finances.enums.GoalType
import br.com.investlog.server.shared.validation.BoundedAmount
import jakarta.validation.constraints.NotNull
import java.math.BigDecimal
import java.time.LocalDate

data class StrategyGoalRequest(

    @field:NotNull(message = "O tipo do objetivo é obrigatório")
    val type: GoalType?,

    @field:BoundedAmount
    val targetAmount: BigDecimal? = null,

    @field:BoundedAmount
    val monthlyIncome: BigDecimal? = null,

    @field:BoundedAmount
    val incomeYield: BigDecimal? = null,

    @field:BoundedAmount
    val monthlyCost: BigDecimal? = null,

    val coverageMonths: Int? = null,

    @field:BoundedAmount
    val monthlyContribution: BigDecimal? = null,

    @field:BoundedAmount
    val realReturn: BigDecimal? = null,

    val startDate: LocalDate? = null,
)
