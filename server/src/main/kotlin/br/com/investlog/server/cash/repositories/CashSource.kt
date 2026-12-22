package br.com.investlog.server.cash.repositories

import br.com.investlog.server.jooq.finances.enums.IncomeType
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class CashSource(
    val resultId: UUID,
    val resultDate: LocalDate,
    val holdingName: String,
    val ticker: String?,
    val amount: BigDecimal,
    val type: String,
    val incomeType: IncomeType?,
)
