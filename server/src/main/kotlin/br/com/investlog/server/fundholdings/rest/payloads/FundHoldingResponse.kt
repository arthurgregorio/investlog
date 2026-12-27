package br.com.investlog.server.fundholdings.rest.payloads

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class FundHoldingResponse(
    val id: UUID,
    val walletId: UUID,
    val typeId: UUID,
    val typeName: String,
    val segmentId: UUID?,
    val segmentName: String?,
    val name: String,
    val currentValue: BigDecimal?,
    val administrationFeeRate: BigDecimal?,
    val performanceFeeRate: BigDecimal?,
    val maturityDate: LocalDate?,
    val daysToMaturity: Int?,
    val issuer: String?,
    val liquidity: FundLiquidity?,
    val fgcCoverage: FgcCoverage?,
    val valueUpdatedOn: LocalDate,
    val daysSinceValueUpdate: Int,
    val frozen: Boolean,
    val strategyId: UUID,
    val strategyName: String,
    val strategyClassId: UUID,
    val strategyClassName: String,
    val movementCount: Int,
    val firstPurchaseDate: LocalDate?,
    val realizedProfit: BigDecimal?,
)
