package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.jooq.finances.enums.GoalType
import br.com.investlog.server.shared.exceptions.InvalidStrategyException
import br.com.investlog.server.strategygoals.repositories.StrategyGoal
import br.com.investlog.server.strategygoals.rest.payloads.StrategyGoalRequest
import java.math.BigDecimal
import java.time.LocalDate

object GoalRules {

    private val MAXIMUM_PERCENTAGE = BigDecimal("30")
    private val COVERAGE_MONTHS = 1..120

    fun validated(strategyId: Long, request: StrategyGoalRequest, today: LocalDate): StrategyGoal = when (request.type!!) {
        GoalType.NET_WORTH -> accumulation(strategyId, request, today).copy(
            targetAmount = positive(request.targetAmount, "O valor alvo"),
        )

        GoalType.MONTHLY_INCOME -> accumulation(strategyId, request, today).copy(
            monthlyIncome = positive(request.monthlyIncome, "A renda mensal"),
            incomeYield = incomeYield(request.incomeYield),
        )

        GoalType.EMERGENCY_RESERVE -> StrategyGoal(
            strategyId = strategyId,
            type = GoalType.EMERGENCY_RESERVE,
            monthlyCost = positive(request.monthlyCost, "O custo de vida mensal"),
            coverageMonths = coverageMonths(request.coverageMonths),
        )
    }

    private fun accumulation(strategyId: Long, request: StrategyGoalRequest, today: LocalDate): StrategyGoal {
        val contribution = required(request.monthlyContribution, "O aporte mensal")
        if (contribution.signum() < 0) throw InvalidStrategyException("O aporte mensal não pode ser negativo")

        val realReturn = required(request.realReturn, "A rentabilidade real")
        if (realReturn.signum() < 0 || realReturn > MAXIMUM_PERCENTAGE) {
            throw InvalidStrategyException("A rentabilidade real deve ficar entre 0 e 30% ao ano")
        }

        val startDate = required(request.startDate, "A data de início")
        if (startDate.isAfter(today)) throw InvalidStrategyException("A data de início não pode ser depois de hoje")

        return StrategyGoal(
            strategyId = strategyId,
            type = request.type!!,
            monthlyContribution = contribution,
            realReturn = realReturn,
            startDate = startDate,
        )
    }

    private fun incomeYield(value: BigDecimal?): BigDecimal {
        val incomeYield = positive(value, "O rendimento da renda")
        if (incomeYield > MAXIMUM_PERCENTAGE) throw InvalidStrategyException("O rendimento da renda deve ser de no máximo 30% ao ano")
        return incomeYield
    }

    private fun coverageMonths(value: Int?): Int {
        val coverageMonths = required(value, "A quantidade de meses de cobertura")
        if (coverageMonths !in COVERAGE_MONTHS) throw InvalidStrategyException("Os meses de cobertura devem ficar entre 1 e 120")
        return coverageMonths
    }

    private fun positive(value: BigDecimal?, field: String): BigDecimal {
        val amount = required(value, field)
        if (amount.signum() <= 0) throw InvalidStrategyException("$field deve ser maior que zero")
        return amount
    }

    private fun <T : Any> required(value: T?, field: String): T =
        value ?: throw InvalidStrategyException("$field é obrigatório para este objetivo")
}
