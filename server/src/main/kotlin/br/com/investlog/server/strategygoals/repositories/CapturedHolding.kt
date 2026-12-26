package br.com.investlog.server.strategygoals.repositories

import java.math.BigDecimal
import java.time.OffsetDateTime

data class CapturedHolding(
    val key: HoldingKey,
    val userId: Long,
    val strategyId: Long?,
    val createdAt: OffsetDateTime,
    val value: BigDecimal,
    val valuedAtCost: Boolean,
    val quantity: BigDecimal?,
    val costBasis: BigDecimal,
    val exitedQuantity: BigDecimal?,
    val exitedCost: BigDecimal,
    val exitProceeds: BigDecimal,
    val netIncome: BigDecimal,
    val currentPrice: BigDecimal?,
    val rate: BigDecimal,
)
