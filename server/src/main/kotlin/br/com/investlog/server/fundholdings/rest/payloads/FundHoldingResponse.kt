package br.com.investlog.server.fundholdings.rest.payloads

import br.com.investlog.server.results.rest.payloads.WithdrawalResponse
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
    val contributions: List<ContributionResponse>,
    val currentValue: BigDecimal?,
    val administrationFeeRate: BigDecimal?,
    val performanceFeeRate: BigDecimal?,
    val maturityDate: LocalDate?,
    val daysToMaturity: Int?,
    val frozen: Boolean,
    val strategyId: UUID,
    val strategyName: String,
    val strategyClassId: UUID,
    val strategyClassName: String,
    val withdrawals: List<WithdrawalResponse>,
)
