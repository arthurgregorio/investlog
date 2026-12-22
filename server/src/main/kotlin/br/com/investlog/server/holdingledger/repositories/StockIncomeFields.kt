package br.com.investlog.server.holdingledger.repositories

import br.com.investlog.server.jooq.finances.enums.IncomeType
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import org.jooq.Field
import org.jooq.impl.DSL
import java.math.BigDecimal

class StockIncomeFields(holdingId: Field<Long?>) {

    private val isPaymentOfHolding = STOCK_INCOME.STOCK_HOLDING_ID.eq(holdingId)

    val total: Field<BigDecimal?> =
        DSL.field(DSL.select(DSL.sum(STOCK_INCOME.NET_AMOUNT)).from(STOCK_INCOME).where(isPaymentOfHolding))
            .`as`("income_total")

    val lastType: Field<IncomeType?> =
        DSL.field(
            DSL.select(STOCK_INCOME.INCOME_TYPE)
                .from(STOCK_INCOME)
                .where(isPaymentOfHolding)
                .orderBy(STOCK_INCOME.INCOME_DATE.desc(), STOCK_INCOME.CREATED_AT.desc(), STOCK_INCOME.ID.desc())
                .limit(1)
        ).`as`("last_income_type")
}
