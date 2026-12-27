package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.strategygoals.repositories.CapturedHolding
import br.com.investlog.server.strategygoals.repositories.HoldingKey
import br.com.investlog.server.strategygoals.repositories.HoldingMove
import br.com.investlog.server.strategygoals.repositories.StrategyPosition
import java.math.BigDecimal
import java.math.MathContext

class StrategyFlowCalculator(holdings: List<CapturedHolding>, previousPositions: List<StrategyPosition>) {

    private val holdings = holdings.associateBy { holding -> holding.key }
    private val positions = previousPositions.associateBy { position -> position.key }.toMutableMap()
    private val enteringAtMarketValue = mutableSetOf<HoldingKey>()
    private val flows = mutableMapOf<Long, StrategyFlows>()

    fun flowsPerStrategy(moves: List<HoldingMove>): Map<Long, StrategyFlows> {
        moves.forEach(::applyMove)
        followStrategyChanges()
        holdings.values.forEach(::recordDay)

        return flows
    }

    private fun applyMove(move: HoldingMove) {
        if (move.origin == move.destination) return
        val origin = positions[move.origin] ?: return
        if (!move.createdAt.isAfter(origin.capturedAt)) return
        val share = shareOf(origin, move) ?: return

        val movedValue = origin.value.shared(share)
        val movedQuantity = origin.quantity?.shared(share)
        val movedCost = origin.costBasis.shared(share)
        val destination = positions[move.destination]

        if (destination == null) {
            positions[move.destination] = origin.copy(
                key = move.destination,
                value = movedValue,
                quantity = movedQuantity,
                exitedQuantity = origin.exitedQuantity?.let { BigDecimal.ZERO },
                costBasis = movedCost,
                exitedCost = BigDecimal.ZERO,
                exitProceeds = BigDecimal.ZERO,
                netIncome = BigDecimal.ZERO,
            )
            val holding = holdings[move.destination]
            if (holding != null && holding.createdAt.isBefore(move.createdAt)) enteringAtMarketValue += move.destination
        } else {
            positions[move.destination] = destination.copy(
                value = destination.value + movedValue,
                quantity = destination.quantity?.add(movedQuantity ?: BigDecimal.ZERO),
                costBasis = destination.costBasis + movedCost,
            )
            if (destination.strategyId != origin.strategyId) transfer(origin.strategyId, destination.strategyId, movedValue)
        }

        positions[move.origin] = origin.copy(
            value = origin.value - movedValue,
            quantity = origin.quantity?.subtract(movedQuantity ?: BigDecimal.ZERO),
            costBasis = origin.costBasis - movedCost,
        )
    }

    private fun shareOf(origin: StrategyPosition, move: HoldingMove): BigDecimal? {
        if (move.quantity == null) return BigDecimal.ONE
        val storedQuantity = origin.quantity?.takeIf { quantity -> quantity.signum() != 0 } ?: return null

        return move.quantity.divide(storedQuantity, MathContext.DECIMAL128)
    }

    private fun followStrategyChanges() {
        for (position in positions.values.toList()) {
            val strategyId = holdings[position.key]?.strategyId
            if (strategyId == position.strategyId) continue

            if (strategyId == null) {
                record(position.strategyId, StrategyFlows(moneyOut = position.value))
                positions.remove(position.key)
            } else {
                transfer(position.strategyId, strategyId, position.value)
                positions[position.key] = position.copy(strategyId = strategyId)
            }
        }
    }

    private fun recordDay(holding: CapturedHolding) {
        val strategyId = holding.strategyId ?: return
        val position = positions[holding.key]

        val dayFlows = when {
            position == null -> StrategyFlows(moneyIn = holding.value)
            holding.key in enteringAtMarketValue -> StrategyFlows(moneyIn = holding.value - position.value)
            else -> flowsSince(position, holding)
        }

        record(strategyId, dayFlows)
    }

    private fun flowsSince(position: StrategyPosition, holding: CapturedHolding): StrategyFlows {
        val proceeds = holding.exitProceeds - position.exitProceeds
        val income = holding.netIncome - position.netIncome
        val returned = (proceeds + income) * holding.rate
        val moneyOut = returned.max(BigDecimal.ZERO)

        if (position.valuedAtCost != holding.valuedAtCost) {
            return StrategyFlows(moneyIn = holding.value - position.value + moneyOut, moneyOut = moneyOut)
        }

        val reversed = returned.negate().max(BigDecimal.ZERO)
        val invested = investedSince(position, holding)

        return StrategyFlows(
            moneyIn = reversed + invested.max(BigDecimal.ZERO),
            moneyOut = moneyOut + invested.negate().max(BigDecimal.ZERO),
        )
    }

    private fun investedSince(position: StrategyPosition, holding: CapturedHolding): BigDecimal {
        val cost = (holding.costBasis - position.costBasis) + (holding.exitedCost - position.exitedCost)
        if (holding.key.kind == WalletKind.FUNDS) return cost * holding.rate

        val units = (holding.quantity!! - position.quantity!!) + (holding.exitedQuantity!! - position.exitedQuantity!!)

        return when {
            units.abs() <= UNIT_TOLERANCE || cost.abs() <= COST_TOLERANCE -> BigDecimal.ZERO
            holding.currentPrice == null -> cost * holding.rate
            else -> units * holding.currentPrice * holding.rate
        }
    }

    private fun transfer(fromStrategyId: Long, toStrategyId: Long, value: BigDecimal) {
        record(fromStrategyId, StrategyFlows(moneyOut = value))
        record(toStrategyId, StrategyFlows(moneyIn = value))
    }

    private fun record(strategyId: Long, dayFlows: StrategyFlows) {
        flows.merge(strategyId, dayFlows, StrategyFlows::plus)
    }

    private fun BigDecimal.shared(share: BigDecimal): BigDecimal = multiply(share, MathContext.DECIMAL128)

    companion object {
        private val UNIT_TOLERANCE = BigDecimal("0.00000001")
        private val COST_TOLERANCE = BigDecimal("0.01")
    }
}
