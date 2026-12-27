package br.com.investlog.server.ipcasync.repositories

import br.com.investlog.server.jooq.finances.tables.references.IPCA_INDEX
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.time.YearMonth

@Repository
class IpcaRepository(private val dsl: DSLContext) {

    fun findLatestMonth(): YearMonth? =
        dsl.select(DSL.max(IPCA_INDEX.REFERENCE_MONTH))
            .from(IPCA_INDEX)
            .fetchOne()
            ?.value1()
            ?.let(YearMonth::from)

    fun findAll(): Map<YearMonth, BigDecimal> =
        dsl.select(IPCA_INDEX.REFERENCE_MONTH, IPCA_INDEX.VARIATION)
            .from(IPCA_INDEX)
            .fetch()
            .associate { record ->
                YearMonth.from(record.get(IPCA_INDEX.REFERENCE_MONTH)!!) to record.get(IPCA_INDEX.VARIATION)!!
            }

    fun upsert(variations: Map<YearMonth, BigDecimal>) {
        if (variations.isEmpty()) return

        val insert = dsl.insertInto(IPCA_INDEX, IPCA_INDEX.REFERENCE_MONTH, IPCA_INDEX.VARIATION)

        variations.forEach { (month, variation) -> insert.values(month.atDay(1), variation) }

        insert.onConflict(IPCA_INDEX.REFERENCE_MONTH)
            .doUpdate()
            .set(IPCA_INDEX.VARIATION, DSL.excluded(IPCA_INDEX.VARIATION))
            .set(IPCA_INDEX.UPDATED_AT, DSL.currentOffsetDateTime())
            .execute()
    }
}
