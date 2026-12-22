package br.com.investlog.server.holdingledger.repositories

import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryResponse
import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryType
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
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

        val purchases = DSL.select(
            type, externalId, internalId, date, createdAt, quantity,
            unitPrice, grossAmount, fees, taxes, netAmount, profit,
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
        )
            .from(RESULTS)
            .where(source.exitHoldingId.eq(holdingId))

        val entries = purchases.unionAll(exits).asTable("entries")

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
                )
            }

        return SliceImpl(rows.take(pageable.pageSize), pageable, rows.size > pageable.pageSize)
    }
}
