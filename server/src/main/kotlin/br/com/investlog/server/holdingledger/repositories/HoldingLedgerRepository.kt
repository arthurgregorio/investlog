package br.com.investlog.server.holdingledger.repositories

import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryResponse
import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryType
import br.com.investlog.server.jooq.finances.enums.IncomeType
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.data.domain.SliceImpl
import org.springframework.stereotype.Repository
import java.math.BigDecimal

@Repository
class HoldingLedgerRepository(private val dsl: DSLContext) {

    fun findByHolding(kind: WalletKind, holdingId: Long, pageable: Pageable): Slice<HoldingLedgerEntryResponse> {
        val source = HoldingLedgerSource.of(kind)

        val type = DSL.inline(HoldingLedgerEntryType.PURCHASE.name).`as`("entry_type")
        val externalId = source.purchaseExternalId.`as`("external_id")
        val internalId = source.purchaseInternalId.`as`("internal_id")
        val date = source.purchaseDate.`as`("entry_date")
        val createdAt = source.purchaseCreatedAt.`as`("created_at")
        val quantity = source.purchaseQuantity.`as`("quantity")
        val unitPrice = source.purchaseUnitPrice.`as`("unit_price")
        val grossAmount = DSL.castNull(SQLDataType.NUMERIC).`as`("gross_amount")
        val fees = DSL.castNull(SQLDataType.NUMERIC).`as`("fees")
        val taxes = DSL.castNull(SQLDataType.NUMERIC).`as`("taxes")
        val netAmount = source.purchaseAmount.`as`("net_amount")
        val profit = DSL.castNull(SQLDataType.NUMERIC).`as`("profit")
        val incomeType = DSL.castNull(SQLDataType.VARCHAR).`as`("income_type")

        val purchases = DSL.select(
            type, externalId, internalId, date, createdAt, quantity,
            unitPrice, grossAmount, fees, taxes, netAmount, profit, incomeType,
        )
            .from(source.purchaseHoldingId.table)
            .where(source.purchaseHoldingId.eq(holdingId))

        val exits = DSL.select(
            RESULTS.RESULT_TYPE.cast(SQLDataType.VARCHAR),
            RESULTS.EXTERNAL_ID,
            RESULTS.ID,
            RESULTS.RESULT_DATE,
            RESULTS.CREATED_AT,
            RESULTS.QUANTITY,
            RESULTS.GROSS_AMOUNT.div(DSL.nullif(RESULTS.QUANTITY, BigDecimal.ZERO)),
            RESULTS.GROSS_AMOUNT,
            RESULTS.FEES,
            RESULTS.TAXES,
            RESULTS.NET_AMOUNT,
            RESULTS.PROFIT,
            DSL.castNull(SQLDataType.VARCHAR),
        )
            .from(RESULTS)
            .where(source.exitHoldingId.eq(holdingId))

        val payments = DSL.select(
            DSL.inline(HoldingLedgerEntryType.INCOME.name),
            STOCK_INCOME.EXTERNAL_ID,
            STOCK_INCOME.ID,
            STOCK_INCOME.INCOME_DATE,
            STOCK_INCOME.CREATED_AT,
            DSL.castNull(SQLDataType.NUMERIC),
            DSL.castNull(SQLDataType.NUMERIC),
            STOCK_INCOME.GROSS_AMOUNT,
            DSL.castNull(SQLDataType.NUMERIC),
            STOCK_INCOME.TAX,
            STOCK_INCOME.NET_AMOUNT,
            DSL.castNull(SQLDataType.NUMERIC),
            STOCK_INCOME.INCOME_TYPE.cast(SQLDataType.VARCHAR),
        )
            .from(STOCK_INCOME)
            .where(STOCK_INCOME.STOCK_HOLDING_ID.eq(holdingId))

        val movements = purchases.unionAll(exits)
        val entries = (if (source.takesIncome) movements.unionAll(payments) else movements).asTable("entries")

        val rows = dsl.selectFrom(entries)
            .orderBy(
                entries.field(date)!!.desc(),
                entries.field(createdAt)!!.desc(),
                entries.field(internalId)!!.desc(),
                entries.field(externalId)!!.desc(),
            )
            .limit(pageable.pageSize + 1)
            .offset(pageable.offset)
            .fetch { record ->
                HoldingLedgerEntryResponse(
                    id = record.get(externalId)!!,
                    type = HoldingLedgerEntryType.valueOf(record.get(type)!!),
                    date = record.get(date)!!,
                    quantity = record.get(quantity),
                    unitPrice = record.get(unitPrice),
                    grossAmount = record.get(grossAmount),
                    fees = record.get(fees),
                    taxes = record.get(taxes),
                    netAmount = record.get(netAmount)!!,
                    profit = record.get(profit),
                    incomeType = record.get(incomeType)?.let(IncomeType::valueOf),
                )
            }

        return SliceImpl(rows.take(pageable.pageSize), pageable, rows.size > pageable.pageSize)
    }
}
