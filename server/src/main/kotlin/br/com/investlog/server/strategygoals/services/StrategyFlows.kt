package br.com.investlog.server.strategygoals.services

import java.math.BigDecimal

data class StrategyFlows(
    val moneyIn: BigDecimal = BigDecimal.ZERO,
    val moneyOut: BigDecimal = BigDecimal.ZERO,
) {
    operator fun plus(other: StrategyFlows) = StrategyFlows(moneyIn + other.moneyIn, moneyOut + other.moneyOut)
}
