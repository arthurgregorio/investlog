package br.com.investlog.server.holdingledger.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import org.jooq.Field
import org.jooq.impl.DSL
import java.math.BigDecimal
import java.time.LocalDate

class HoldingFigureFields(kind: WalletKind, holdingId: Field<Long?>) {

    private val source = HoldingLedgerSource.of(kind)
    private val isPurchaseOfHolding = source.purchaseHoldingId.eq(holdingId)
    private val isExitOfHolding = source.exitHoldingId.eq(holdingId)

    val movementCount: Field<Int> =
        DSL.field(DSL.selectCount().from(source.purchaseHoldingId.table).where(isPurchaseOfHolding))
            .plus(DSL.field(DSL.selectCount().from(RESULTS).where(isExitOfHolding)))
            .`as`("movement_count")

    val firstPurchaseDate: Field<LocalDate?> =
        DSL.field(
            DSL.select(DSL.min(source.purchaseDate))
                .from(source.purchaseHoldingId.table)
                .where(isPurchaseOfHolding)
        ).`as`("first_purchase_date")

    val realizedProfit: Field<BigDecimal?> =
        DSL.field(DSL.select(DSL.sum(RESULTS.PROFIT)).from(RESULTS).where(isExitOfHolding))
            .`as`("realized_profit")
}
