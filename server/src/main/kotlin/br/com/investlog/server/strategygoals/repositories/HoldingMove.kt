package br.com.investlog.server.strategygoals.repositories

import java.math.BigDecimal
import java.time.OffsetDateTime

data class HoldingMove(
    val origin: HoldingKey,
    val destination: HoldingKey,
    val quantity: BigDecimal?,
    val createdAt: OffsetDateTime,
)
