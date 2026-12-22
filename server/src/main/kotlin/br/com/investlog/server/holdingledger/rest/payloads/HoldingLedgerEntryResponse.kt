package br.com.investlog.server.holdingledger.rest.payloads

import br.com.investlog.server.jooq.finances.enums.IncomeType
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class HoldingLedgerEntryResponse(
    val id: UUID,
    val type: HoldingLedgerEntryType,
    val date: LocalDate,
    val quantity: BigDecimal?,
    val unitPrice: BigDecimal?,
    val grossAmount: BigDecimal?,
    val fees: BigDecimal?,
    val taxes: BigDecimal?,
    val netAmount: BigDecimal,
    val profit: BigDecimal?,
    val incomeType: IncomeType?,
)
