package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.shared.exceptions.InvalidStrategyException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.shared.security.CurrentUserProvider
import br.com.investlog.server.strategies.repositories.StrategyRepository
import br.com.investlog.server.strategies.repositories.StrategyRow
import br.com.investlog.server.strategies.services.Shares
import br.com.investlog.server.strategygoals.repositories.StrategyGoal
import br.com.investlog.server.strategygoals.repositories.StrategyGoalRepository
import br.com.investlog.server.strategygoals.repositories.StrategyHoldingRepository
import br.com.investlog.server.strategygoals.repositories.StrategySnapshotRepository
import br.com.investlog.server.strategygoals.rest.payloads.GoalResponse
import br.com.investlog.server.strategygoals.rest.payloads.StrategyGoalRequest
import br.com.investlog.server.strategygoals.rest.payloads.StrategyGoalResponse
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StrategyGoalService(
    private val currentUserProvider: CurrentUserProvider,
    private val strategyRepository: StrategyRepository,
    private val strategyGoalRepository: StrategyGoalRepository,
    private val strategyHoldingRepository: StrategyHoldingRepository,
    private val strategySnapshotRepository: StrategySnapshotRepository,
    private val goalProgressService: GoalProgressService,
    private val goalCalendar: GoalCalendar,
) {

    fun find(strategyExternalId: UUID): StrategyGoalResponse {
        val userId = currentUserProvider.getCurrentUser().id
        val strategy = goalStrategy(userId, strategyExternalId)
        val goal = strategyGoalRepository.findByStrategy(strategy.id) ?: return StrategyGoalResponse(null)

        return StrategyGoalResponse(toResponse(goal), goalProgressService.progress(userId, goal))
    }

    @Transactional
    fun save(strategyExternalId: UUID, request: StrategyGoalRequest): GoalResponse {
        val userId = currentUserProvider.getCurrentUser().id
        val strategy = goalStrategy(userId, strategyExternalId)
        val today = goalCalendar.today()
        val requested = GoalRules.validated(strategy.id, request, today)
        val goal = anchored(userId, requested, strategyGoalRepository.findByStrategy(strategy.id), today)

        strategyGoalRepository.save(goal)

        return toResponse(goal)
    }

    @Transactional
    fun delete(strategyExternalId: UUID) {
        val strategy = goalStrategy(currentUserProvider.getCurrentUser().id, strategyExternalId)

        if (strategyGoalRepository.delete(strategy.id) == 0) {
            throw NotFoundException("Esta estratégia não tem objetivo")
        }
    }

    private fun goalStrategy(userId: Long, externalId: UUID): StrategyRow {
        val strategy = strategyRepository.findByExternalId(userId, externalId)
            ?: throw NotFoundException("Estratégia não encontrada: $externalId")
        if (strategy.isDefault) throw InvalidStrategyException("A estratégia padrão não tem objetivo")
        return strategy
    }

    private fun anchored(userId: Long, goal: StrategyGoal, current: StrategyGoal?, today: LocalDate): StrategyGoal {
        val startDate = goal.startDate ?: return goal

        if (current?.startDate == startDate) {
            return goal.copy(anchorDate = current.anchorDate, startValue = current.startValue)
        }

        val recorded = if (startDate == today) {
            null
        } else {
            strategySnapshotRepository.findLastSnapshotUpTo(goal.strategyId, startDate)
                ?: strategySnapshotRepository.findFirstSnapshot(goal.strategyId)
        }

        return goal.copy(
            anchorDate = recorded?.date ?: today,
            startValue = recorded?.value ?: liveValue(userId, goal.strategyId),
        )
    }

    private fun liveValue(userId: Long, strategyId: Long): BigDecimal =
        strategyHoldingRepository.findStrategyValues(userId)[strategyId] ?: BigDecimal.ZERO

    private fun toResponse(goal: StrategyGoal) = GoalResponse(
        type = goal.type,
        targetAmount = goal.targetAmount,
        monthlyIncome = goal.monthlyIncome,
        incomeYield = goal.incomeYield,
        monthlyCost = goal.monthlyCost,
        coverageMonths = goal.coverageMonths,
        monthlyContribution = goal.monthlyContribution,
        realReturn = goal.realReturn,
        startDate = goal.startDate,
        anchorDate = goal.anchorDate,
        startValue = goal.startValue?.let(Shares::money),
    )
}
