package br.com.investlog.server.stockincome.rest.payloads

import br.com.investlog.server.jooq.finances.enums.IncomeType
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class IncomeResponse(
    val id: UUID,
    val holdingId: UUID,
    val ticker: String,
    val holdingName: String,
    val holdingStatus: String,
    val walletId: UUID,
    val walletName: String,
    val walletCurrency: String,
    val incomeDate: LocalDate,
    val type: IncomeType,
    val grossAmount: BigDecimal,
    val tax: BigDecimal,
    val netAmount: BigDecimal,
)
