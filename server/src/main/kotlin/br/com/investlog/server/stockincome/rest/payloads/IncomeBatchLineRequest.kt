package br.com.investlog.server.stockincome.rest.payloads

import br.com.investlog.server.jooq.finances.enums.IncomeType
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class IncomeBatchLineRequest(
    val holdingId: UUID? = null,
    val incomeDate: LocalDate? = null,
    val type: IncomeType? = null,
    val grossAmount: BigDecimal? = null,
    val tax: BigDecimal? = null,
) {
    fun toPayment() = IncomeRequest(incomeDate, type, grossAmount, tax)
}
