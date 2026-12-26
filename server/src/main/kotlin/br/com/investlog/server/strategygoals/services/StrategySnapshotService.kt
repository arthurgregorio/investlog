package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.strategygoals.repositories.CapturedHolding
import br.com.investlog.server.strategygoals.repositories.StrategyHoldingRepository
import br.com.investlog.server.strategygoals.repositories.StrategyPosition
import br.com.investlog.server.strategygoals.repositories.StrategySnapshot
import br.com.investlog.server.strategygoals.repositories.StrategySnapshotRepository
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import java.time.OffsetDateTime

private val logger = KotlinLogging.logger {}

@Service
@Transactional(readOnly = true)
class StrategySnapshotService(
    private val strategySnapshotRepository: StrategySnapshotRepository,
    private val strategyHoldingRepository: StrategyHoldingRepository,
) {

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    fun captureSnapshots(snapshotDate: LocalDate) {
        val capturedAt = strategySnapshotRepository.findTransactionTimestamp()
        val strategies = strategySnapshotRepository.findTrackedStrategies()
        val holdings = strategyHoldingRepository.findEveryHolding()
        val flows = flowsPerStrategy(holdings, strategySnapshotRepository.findPositions())

        val trackedHoldings = holdings.filter { holding -> holding.strategyId != null }
        val values = trackedHoldings.groupBy { holding -> holding.strategyId!! }
            .mapValues { (_, strategyHoldings) -> strategyHoldings.sumOf { holding -> holding.value } }

        val previousSnapshots = strategySnapshotRepository.findLatestSnapshotsBefore(snapshotDate)
        val todaySnapshots = strategySnapshotRepository.findSnapshotsOn(snapshotDate)

        for (strategy in strategies) {
            val today = todaySnapshots[strategy.id]
            val dayFlows = (flows[strategy.id] ?: StrategyFlows()) +
                StrategyFlows(today?.moneyIn ?: BigDecimal.ZERO, today?.moneyOut ?: BigDecimal.ZERO)
            val value = values[strategy.id] ?: BigDecimal.ZERO

            strategySnapshotRepository.upsert(
                StrategySnapshot(
                    strategyId = strategy.id,
                    date = snapshotDate,
                    value = value,
                    moneyIn = dayFlows.moneyIn,
                    moneyOut = dayFlows.moneyOut,
                    returnIndex = returnIndexOf(previousSnapshots[strategy.id], value, dayFlows),
                )
            )
        }

        strategySnapshotRepository.replacePositions(trackedHoldings.map { holding -> positionOf(holding, capturedAt) })

        logger.info { "Strategy snapshot capture completed: date=$snapshotDate strategies=${strategies.size}" }
    }

    private fun flowsPerStrategy(
        holdings: List<CapturedHolding>,
        positions: List<StrategyPosition>,
    ): Map<Long, StrategyFlows> {
        val oldestCapture = positions.minOfOrNull { position -> position.capturedAt }
        val moves = oldestCapture?.let(strategySnapshotRepository::findMovesAfter).orEmpty()
        val holdingsPerUser = holdings.groupBy { holding -> holding.userId }
        val positionsPerUser = positions.groupBy { position -> position.userId }

        return (holdingsPerUser.keys + positionsPerUser.keys)
            .map { userId ->
                StrategyFlowCalculator(holdingsPerUser[userId].orEmpty(), positionsPerUser[userId].orEmpty())
                    .flowsPerStrategy(moves)
            }
            .fold(emptyMap()) { accumulated, userFlows -> accumulated + userFlows }
    }

    private fun returnIndexOf(previous: StrategySnapshot?, value: BigDecimal, flows: StrategyFlows): BigDecimal {
        if (previous == null) return BigDecimal.ONE
        val invested = previous.value + flows.moneyIn
        if (invested.signum() == 0) return previous.returnIndex

        return previous.returnIndex
            .multiply(value + flows.moneyOut, MathContext.DECIMAL128)
            .divide(invested, MathContext.DECIMAL128)
    }

    private fun positionOf(holding: CapturedHolding, capturedAt: OffsetDateTime) = StrategyPosition(
        key = holding.key,
        userId = holding.userId,
        strategyId = holding.strategyId!!,
        value = holding.value,
        quantity = holding.quantity,
        exitedQuantity = holding.exitedQuantity,
        costBasis = holding.costBasis,
        exitedCost = holding.exitedCost,
        exitProceeds = holding.exitProceeds,
        netIncome = holding.netIncome,
        valuedAtCost = holding.valuedAtCost,
        capturedAt = capturedAt,
    )
}
