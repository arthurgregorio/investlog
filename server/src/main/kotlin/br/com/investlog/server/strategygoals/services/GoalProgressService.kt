package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.configurations.ConfigurationKey
import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.ipcasync.repositories.IpcaRepository
import br.com.investlog.server.jooq.finances.enums.GoalType
import br.com.investlog.server.shared.security.CurrentUserProvider
import br.com.investlog.server.strategies.repositories.StrategyRepository
import br.com.investlog.server.strategies.services.Shares
import br.com.investlog.server.strategygoals.repositories.StrategyGoal
import br.com.investlog.server.strategygoals.repositories.StrategyGoalRepository
import br.com.investlog.server.strategygoals.repositories.StrategyHoldingRepository
import br.com.investlog.server.strategygoals.repositories.StrategySnapshotRepository
import br.com.investlog.server.strategygoals.rest.payloads.GoalProgressResponse
import br.com.investlog.server.strategygoals.rest.payloads.GoalSummaryResponse
import br.com.investlog.server.strategygoals.rest.payloads.IpcaStatusResponse
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

@Service
@Transactional(readOnly = true)
class GoalProgressService(
    private val currentUserProvider: CurrentUserProvider,
    private val strategyRepository: StrategyRepository,
    private val strategyGoalRepository: StrategyGoalRepository,
    private val strategyHoldingRepository: StrategyHoldingRepository,
    private val strategySnapshotRepository: StrategySnapshotRepository,
    private val ipcaRepository: IpcaRepository,
    private val configurationService: ConfigurationService,
    private val goalCalendar: GoalCalendar,
) {

    fun progress(userId: Long, goal: StrategyGoal): GoalProgressResponse {
        val today = goalCalendar.today()
        val inflation = InflationSeries(ipcaRepository.findAll(), today)
        val currentValue = strategyHoldingRepository.findStrategyValues(userId)[goal.strategyId] ?: BigDecimal.ZERO
        val records = strategySnapshotRepository.findSnapshots(goal.strategyId)
        val evaluation = GoalEvaluator.evaluate(goal, currentValue, inflation, today)
        val performance = GoalReturnCalculator.calculate(records, goal.anchorDate, inflation)
        val series = GoalSeriesBuilder.build(goal, records, evaluation, inflation, today)

        return GoalProgressResponse(
            currentValue = Shares.money(currentValue),
            percentage = evaluation.percentage,
            status = evaluation.status,
            requiredAmount = evaluation.requiredAmount?.let(Shares::money),
            averageMonthlyIncome = averageMonthlyIncome(userId, goal, inflation, today),
            coveredMonths = evaluation.coveredMonths?.let(::months),
            missingMonths = evaluation.missingMonths?.let(::months),
            missingAmount = evaluation.missingAmount?.let(Shares::money),
            forecastMonth = evaluation.forecastMonth,
            plannedMonth = evaluation.plannedMonth,
            plannedToday = evaluation.plannedToday?.let(Shares::money),
            nominalReturn = performance?.nominal,
            inflation = performance?.inflation,
            realReturn = performance?.real,
            returnSince = performance?.since,
            recording = configurationService.isEnabled(ConfigurationKey.WALLET_SNAPSHOT_ENABLED),
            firstRecordDate = records.firstOrNull()?.date,
            ipca = IpcaStatusResponse(
                syncEnabled = configurationService.isEnabled(ConfigurationKey.IPCA_SYNC_ENABLED),
                lastMonth = inflation.lastMonth,
            ),
            actual = series.actual,
            planned = series.planned,
            projection = series.projection,
        )
    }

    fun summaries(): List<GoalSummaryResponse> {
        val userId = currentUserProvider.getCurrentUser().id
        val strategies = strategyRepository.findAll(userId)
        val goals = strategyGoalRepository.findByStrategies(strategies.map { strategy -> strategy.id })
        val values = strategyHoldingRepository.findStrategyValues(userId)
        val today = goalCalendar.today()
        val inflation = InflationSeries(ipcaRepository.findAll(), today)

        return strategies.mapNotNull { strategy ->
            goals[strategy.id]?.let { goal ->
                val evaluation = GoalEvaluator.evaluate(goal, values[strategy.id] ?: BigDecimal.ZERO, inflation, today)

                GoalSummaryResponse(
                    strategyId = strategy.externalId,
                    type = goal.type,
                    percentage = evaluation.percentage,
                    status = evaluation.status,
                    currentValue = Shares.money(evaluation.currentValue),
                    targetAmount = goal.targetAmount,
                    requiredAmount = evaluation.requiredAmount?.let(Shares::money),
                    monthlyIncome = goal.monthlyIncome,
                    coveredMonths = evaluation.coveredMonths?.let(::months),
                    coverageMonths = goal.coverageMonths,
                    missingMonths = evaluation.missingMonths?.let(::months),
                    forecastMonth = evaluation.forecastMonth,
                )
            }
        }
    }

    private fun averageMonthlyIncome(
        userId: Long,
        goal: StrategyGoal,
        inflation: InflationSeries,
        today: LocalDate,
    ): BigDecimal? {
        if (goal.type != GoalType.MONTHLY_INCOME) return null

        val received = strategyHoldingRepository
            .findStrategyIncome(userId, goal.strategyId, today.minusMonths(INCOME_MONTHS).plusDays(1), today)
            .fold(BigDecimal.ZERO) { total, income ->
                total + income.amount.multiply(inflation.factor(YearMonth.from(income.date)), MathContext.DECIMAL128)
            }

        return Shares.money(received.divide(INCOME_MONTHS.toBigDecimal(), MathContext.DECIMAL128))
    }

    private fun months(value: BigDecimal): BigDecimal = value.setScale(1, RoundingMode.HALF_EVEN)

    companion object {
        private const val INCOME_MONTHS = 12L
    }
}
