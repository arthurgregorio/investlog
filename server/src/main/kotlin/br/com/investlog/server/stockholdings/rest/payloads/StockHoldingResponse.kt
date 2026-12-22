package br.com.investlog.server.stockholdings.rest.payloads

import br.com.investlog.server.jooq.finances.enums.IncomeType
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class StockHoldingResponse(
    val id: UUID,
    val walletId: UUID,
    val typeId: UUID,
    val typeName: String,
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
    val incomeTotal: BigDecimal?,
    val lastIncomeType: IncomeType?,
)
