package br.com.investlog.server.cryptoholdings.rest.payloads

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class CryptoHoldingResponse(
    val id: UUID,
    val walletId: UUID,
    val typeId: UUID?,
    val typeName: String?,
    val segmentId: UUID?,
    val segmentName: String?,
    val ticker: String,
    val name: String,
    val currentPrice: BigDecimal?,
    val frozen: Boolean,
    val strategyId: UUID,
    val strategyName: String,
    val strategyClassId: UUID,
    val strategyClassName: String,
    val movementCount: Int,
    val firstPurchaseDate: LocalDate?,
    val realizedProfit: BigDecimal?,
)
