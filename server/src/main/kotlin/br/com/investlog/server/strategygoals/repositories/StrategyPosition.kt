package br.com.investlog.server.strategygoals.repositories

import java.math.BigDecimal
import java.time.OffsetDateTime

data class StrategyPosition(
    val key: HoldingKey,
    val userId: Long,
    val strategyId: Long,
    val value: BigDecimal,
    val quantity: BigDecimal?,
    val exitedQuantity: BigDecimal?,
    val costBasis: BigDecimal,
    val exitedCost: BigDecimal,
    val exitProceeds: BigDecimal,
    val netIncome: BigDecimal,
    val valuedAtCost: Boolean,
    val capturedAt: OffsetDateTime,
)
