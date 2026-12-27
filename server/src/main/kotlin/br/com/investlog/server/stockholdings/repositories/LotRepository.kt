package br.com.investlog.server.stockholdings.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.shared.utils.resultHoldingColumnOf
import br.com.investlog.server.stockholdings.rest.payloads.LotCreateRequest
import br.com.investlog.server.stockholdings.rest.payloads.LotResponse
import br.com.investlog.server.stockholdings.rest.payloads.LotUpdateRequest
import org.jooq.DSLContext
import org.jooq.Field
import org.jooq.Record
import org.jooq.Record4
import org.jooq.TableField
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

@Repository
abstract class LotRepository<R : Record>(
    private val dsl: DSLContext,
    private val columns: Columns<R>,
) {

    class Columns<R : Record>(
        val kind: WalletKind,
        val externalId: TableField<R, UUID?>,
        val holdingId: TableField<R, Long?>,
        val lotDate: TableField<R, LocalDate?>,
        val quantity: TableField<R, BigDecimal?>,
        val price: TableField<R, BigDecimal?>,
        val purchaseAmount: TableField<R, BigDecimal?>,
    ) {
        val table = externalId.table!!
    }

    fun addLot(holdingInternalId: Long, request: LotCreateRequest): LotResponse =
        dsl.insertInto(columns.table)
            .set(columns.holdingId, holdingInternalId)
            .set(columns.lotDate, request.lotDate)
            .set(columns.quantity, request.quantity)
            .set(columns.price, request.price)
            .returningResult(columns.externalId, columns.lotDate, columns.quantity, columns.price)
            .fetchSingle()
            .toLot()

    fun updateLot(holdingInternalId: Long, externalId: UUID, request: LotUpdateRequest): LotResponse? {
        val changes = buildMap<Field<*>, Any> {
            put(columns.lotDate, request.lotDate)
            request.quantity?.let { put(columns.quantity, it) }
            request.price?.let { put(columns.price, it) }
            val newQuantity = request.quantity?.let { DSL.`val`(it) } ?: columns.quantity
            val newPrice = request.price?.let { DSL.`val`(it) } ?: columns.price
            put(
                columns.purchaseAmount,
                columns.purchaseAmount.plus(newQuantity.mul(newPrice).minus(columns.quantity.mul(columns.price))),
            )
        }
        return dsl.update(columns.table)
            .set(changes)
            .where(columns.holdingId.eq(holdingInternalId))
            .and(columns.externalId.eq(externalId))
            .returningResult(columns.externalId, columns.lotDate, columns.quantity, columns.price)
            .fetchOne()
            ?.toLot()
    }

    fun sumQuantity(holdingInternalId: Long): BigDecimal =
        dsl.select(DSL.coalesce(DSL.sum(columns.quantity), BigDecimal.ZERO))
            .from(columns.table)
            .where(columns.holdingId.eq(holdingInternalId))
            .fetchSingle()
            .value1()

    fun sumExitedQuantity(holdingInternalId: Long): BigDecimal =
        dsl.select(DSL.coalesce(DSL.sum(RESULTS.QUANTITY), BigDecimal.ZERO))
            .from(RESULTS)
            .where(resultHoldingColumnOf(columns.kind).eq(holdingInternalId))
            .fetchSingle()
            .value1()

    fun deleteByExternalId(holdingInternalId: Long, externalId: UUID): Int =
        dsl.deleteFrom(columns.table)
            .where(columns.holdingId.eq(holdingInternalId))
            .and(columns.externalId.eq(externalId))
            .execute()

    private fun Record4<UUID?, LocalDate?, BigDecimal?, BigDecimal?>.toLot() = LotResponse(
        id = value1()!!,
        lotDate = value2()!!,
        quantity = value3()!!,
        price = value4()!!,
    )
}
