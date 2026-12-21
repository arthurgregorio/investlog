package br.com.investlog.server.strategies.rest.payloads

import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class HoldingAllocationResponse(
    val kind: String,
    val id: UUID,
    val walletId: UUID,
    val walletName: String,
    val ticker: String?,
    val name: String,
    val typeLabel: String?,
    val segmentLabel: String?,
    val maturityDate: LocalDate?,
    val daysToMaturity: Int?,
    val frozen: Boolean,
    val targetPercentage: BigDecimal,
    val typed: Boolean,
    val actualPercentage: BigDecimal,
    val driftPercentagePoints: BigDecimal,
    val driftValue: BigDecimal,
    val value: BigDecimal,
)
