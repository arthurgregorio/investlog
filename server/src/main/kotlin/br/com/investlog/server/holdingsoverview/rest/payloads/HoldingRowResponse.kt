package br.com.investlog.server.holdingsoverview.rest.payloads

import br.com.investlog.server.fundholdings.rest.payloads.FgcCoverage
import br.com.investlog.server.fundholdings.rest.payloads.FundLiquidity
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class HoldingRowResponse(
    val id: UUID,
    val kind: String,
    val name: String,
    val ticker: String?,
    val typeLabel: String?,
    val segmentLabel: String?,
    val walletId: UUID,
    val walletName: String,
    val walletCurrency: String,
    val quantity: BigDecimal?,
    val costBasis: BigDecimal,
    val currentPrice: BigDecimal?,
    val currentValue: BigDecimal?,
    val frozen: Boolean,
    val gain: BigDecimal?,
    val gainPct: BigDecimal?,
    val maturityDate: LocalDate?,
    val daysToMaturity: Int?,
    val issuer: String? = null,
    val liquidity: FundLiquidity? = null,
    val fgcCoverage: FgcCoverage? = null,
    val valueUpdatedOn: LocalDate? = null,
    val daysSinceValueUpdate: Int? = null,
    val strategyId: UUID? = null,
    val strategyName: String? = null,
    val strategyClassId: UUID? = null,
    val strategyClassName: String? = null,
)
