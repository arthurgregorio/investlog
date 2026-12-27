package br.com.investlog.server.fixedincome.repositories

import br.com.investlog.server.fundholdings.rest.payloads.FgcCoverage
import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_VALUED
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Repository
import java.math.BigDecimal

@Repository
class FixedIncomeRepository(private val dsl: DSLContext) {

    fun findValuedFunds(userId: Long, displayCurrencyRate: BigDecimal): List<ValuedFund> {
        val valued = HOLDINGS_VALUED.`as`("valued")
        val displayValue = valued.CURRENT_VALUE.mul(valued.RATE).div(displayCurrencyRate)

        return dsl.select(
            valued.EXTERNAL_ID,
            valued.WALLET_EXTERNAL_ID,
            valued.NAME,
            valued.ISSUER,
            valued.FGC_COVERAGE,
            valued.MATURITY_DATE,
            displayValue.`as`("display_value"),
        )
            .from(valued)
            .where(valued.USER_ID.eq(userId))
            .and(valued.KIND.eq(WalletKind.FUNDS))
            .and(valued.STATUS.eq(HoldingStatus.ACTIVE))
            .and(valued.CURRENT_VALUE.isNotNull)
            .orderBy(valued.MATURITY_DATE.asc().nullsLast(), DSL.lower(valued.NAME).asc(), valued.EXTERNAL_ID.asc())
            .fetch { record ->
                ValuedFund(
                    holdingId = record.get(valued.EXTERNAL_ID)!!,
                    walletId = record.get(valued.WALLET_EXTERNAL_ID)!!,
                    name = record.get(valued.NAME)!!,
                    issuer = record.get(valued.ISSUER),
                    fgcCoverage = FgcCoverage.of(record.get(valued.FGC_COVERAGE)),
                    maturityDate = record.get(valued.MATURITY_DATE),
                    value = record.get("display_value", BigDecimal::class.java)!!,
                )
            }
    }
}
