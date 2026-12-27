package br.com.investlog.server.fixedincome.rest.payloads

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class FixedIncomeResponse(
    val currency: String,
    val netWorth: BigDecimal,
    val fgcLimit: BigDecimal,
    val concentration: ConcentrationSettingResponse,
    val withIssuer: WithIssuerResponse,
    val covered: CoveredResponse,
    val maturingIn12Months: MaturingSoonResponse,
    val withoutIssuer: WithoutIssuerResponse,
    val issuers: List<IssuerExposureResponse>,
    val funds: List<FixedIncomeFundResponse>,
)

data class ConcentrationSettingResponse(
    val enabled: Boolean,
    val limitPercentage: BigDecimal,
)

data class WithIssuerResponse(
    val amount: BigDecimal,
    val issuerCount: Int,
    val fundCount: Int,
)

data class CoveredResponse(
    val guaranteedAmount: BigDecimal,
    val excessAmount: BigDecimal,
)

data class MaturingSoonResponse(
    val amount: BigDecimal,
    val fundCount: Int,
    val nextMaturityDate: LocalDate?,
)

data class WithoutIssuerResponse(
    val amount: BigDecimal,
    val fundCount: Int,
)

data class IssuerExposureResponse(
    val issuer: String,
    val fundCount: Int,
    val coveredAmount: BigDecimal,
    val notCoveredAmount: BigDecimal,
    val totalAmount: BigDecimal,
    val netWorthPercentage: BigDecimal?,
    val treasury: Boolean,
    val fgcExcessAmount: BigDecimal,
    val fgcRemainingAmount: BigDecimal?,
    val concentrationPercentage: BigDecimal?,
    val overConcentration: Boolean,
)

data class FixedIncomeFundResponse(
    val holdingId: UUID,
    val walletId: UUID,
    val name: String,
    val issuer: String?,
    val maturityDate: LocalDate?,
    val daysToMaturity: Int?,
    val currentValue: BigDecimal,
)
