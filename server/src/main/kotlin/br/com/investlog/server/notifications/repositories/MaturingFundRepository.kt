package br.com.investlog.server.notifications.repositories

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import org.jooq.DSLContext
import org.springframework.stereotype.Repository
import java.time.LocalDate

@Repository
class MaturingFundRepository(private val dsl: DSLContext) {

    fun findActiveMaturingOn(userId: Long, maturityDates: Collection<LocalDate>): List<MaturingFund> =
        dsl.select(
            HOLDINGS_OVERVIEW.NAME,
            HOLDINGS_OVERVIEW.WALLET_NAME,
            HOLDINGS_OVERVIEW.WALLET_CURRENCY,
            HOLDINGS_OVERVIEW.CURRENT_VALUE,
            HOLDINGS_OVERVIEW.MATURITY_DATE,
        )
            .from(HOLDINGS_OVERVIEW)
            .where(HOLDINGS_OVERVIEW.USER_ID.eq(userId))
            .and(HOLDINGS_OVERVIEW.KIND.eq(WalletKind.FUNDS))
            .and(HOLDINGS_OVERVIEW.STATUS.eq(HoldingStatus.ACTIVE))
            .and(HOLDINGS_OVERVIEW.MATURITY_DATE.`in`(maturityDates))
            .orderBy(
                HOLDINGS_OVERVIEW.MATURITY_DATE,
                HOLDINGS_OVERVIEW.NAME,
                HOLDINGS_OVERVIEW.WALLET_NAME,
                HOLDINGS_OVERVIEW.EXTERNAL_ID,
            )
            .fetch { record ->
                MaturingFund(
                    name = record.get(HOLDINGS_OVERVIEW.NAME)!!,
                    walletName = record.get(HOLDINGS_OVERVIEW.WALLET_NAME)!!,
                    walletCurrency = record.get(HOLDINGS_OVERVIEW.WALLET_CURRENCY)!!,
                    currentValue = record.get(HOLDINGS_OVERVIEW.CURRENT_VALUE),
                    maturityDate = record.get(HOLDINGS_OVERVIEW.MATURITY_DATE)!!,
                )
            }
}
