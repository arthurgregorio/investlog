package br.com.investlog.server.stockincome.repositories

import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.shared.utils.pagedModelOf
import br.com.investlog.server.stockincome.rest.payloads.IncomeHoldingResponse
import br.com.investlog.server.stockincome.rest.payloads.IncomeRequest
import br.com.investlog.server.stockincome.rest.payloads.IncomeResponse
import org.jooq.DSLContext
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.stereotype.Repository
import java.math.BigDecimal
import java.util.UUID

@Repository
class StockIncomeRepository(private val dsl: DSLContext) {

    fun findHoldingId(userId: Long, walletId: UUID, holdingId: UUID): Long? =
        dsl.select(STOCK_HOLDINGS.ID)
            .from(STOCK_HOLDINGS)
            .join(WALLETS).on(WALLETS.ID.eq(STOCK_HOLDINGS.WALLET_ID))
            .where(WALLETS.USER_ID.eq(userId))
            .and(WALLETS.EXTERNAL_ID.eq(walletId))
            .and(STOCK_HOLDINGS.EXTERNAL_ID.eq(holdingId))
            .fetchOne(STOCK_HOLDINGS.ID)

    fun findHoldingIds(userId: Long, holdingIds: Collection<UUID>): Map<UUID, Long> =
        dsl.select(STOCK_HOLDINGS.EXTERNAL_ID, STOCK_HOLDINGS.ID)
            .from(STOCK_HOLDINGS)
            .join(WALLETS).on(WALLETS.ID.eq(STOCK_HOLDINGS.WALLET_ID))
            .where(WALLETS.USER_ID.eq(userId))
            .and(STOCK_HOLDINGS.EXTERNAL_ID.`in`(holdingIds))
            .fetch()
            .associate { record -> record.get(STOCK_HOLDINGS.EXTERNAL_ID)!! to record.get(STOCK_HOLDINGS.ID)!! }

    fun findIncomeId(holdingId: Long, incomeId: UUID): Long? =
        dsl.select(STOCK_INCOME.ID)
            .from(STOCK_INCOME)
            .where(STOCK_INCOME.STOCK_HOLDING_ID.eq(holdingId))
            .and(STOCK_INCOME.EXTERNAL_ID.eq(incomeId))
            .fetchOne(STOCK_INCOME.ID)

    fun insert(holdingId: Long, request: IncomeRequest) {
        dsl.insertInto(STOCK_INCOME)
            .set(STOCK_INCOME.STOCK_HOLDING_ID, holdingId)
            .set(STOCK_INCOME.INCOME_TYPE, request.type!!)
            .set(STOCK_INCOME.INCOME_DATE, request.incomeDate!!)
            .set(STOCK_INCOME.GROSS_AMOUNT, request.grossAmount!!)
            .set(STOCK_INCOME.TAX, request.tax ?: BigDecimal.ZERO)
            .execute()
    }

    fun insertAll(payments: List<Pair<Long, IncomeRequest>>) {
        payments.fold(
            dsl.insertInto(
                STOCK_INCOME,
                STOCK_INCOME.STOCK_HOLDING_ID,
                STOCK_INCOME.INCOME_TYPE,
                STOCK_INCOME.INCOME_DATE,
                STOCK_INCOME.GROSS_AMOUNT,
                STOCK_INCOME.TAX,
            )
        ) { insert, (holdingId, payment) ->
            insert.values(holdingId, payment.type!!, payment.incomeDate!!, payment.grossAmount!!, payment.tax ?: BigDecimal.ZERO)
        }
            .execute()
    }

    fun update(incomeId: Long, request: IncomeRequest) {
        dsl.update(STOCK_INCOME)
            .set(STOCK_INCOME.INCOME_TYPE, request.type!!)
            .set(STOCK_INCOME.INCOME_DATE, request.incomeDate!!)
            .set(STOCK_INCOME.GROSS_AMOUNT, request.grossAmount!!)
            .set(STOCK_INCOME.TAX, request.tax ?: BigDecimal.ZERO)
            .where(STOCK_INCOME.ID.eq(incomeId))
            .execute()
    }

    fun delete(incomeId: Long) {
        dsl.deleteFrom(STOCK_INCOME)
            .where(STOCK_INCOME.ID.eq(incomeId))
            .execute()
    }

    fun findAll(userId: Long, pageable: Pageable): PagedModel<IncomeResponse> {
        val stockIncome = STOCK_INCOME.`as`("stock_income")
        val stockHoldings = STOCK_HOLDINGS.`as`("stock_holdings")
        val wallets = WALLETS.`as`("wallets")
        val ownedByUser = wallets.USER_ID.eq(userId)

        val content = dsl.select(
            stockIncome.EXTERNAL_ID,
            stockIncome.INCOME_DATE,
            stockIncome.INCOME_TYPE,
            stockIncome.GROSS_AMOUNT,
            stockIncome.TAX,
            stockIncome.NET_AMOUNT,
            stockHoldings.EXTERNAL_ID,
            stockHoldings.TICKER,
            stockHoldings.NAME,
            stockHoldings.STATUS,
            wallets.EXTERNAL_ID,
            wallets.NAME,
            wallets.CURRENCY,
        )
            .from(stockIncome)
            .join(stockHoldings).on(stockHoldings.ID.eq(stockIncome.STOCK_HOLDING_ID))
            .join(wallets).on(wallets.ID.eq(stockHoldings.WALLET_ID))
            .where(ownedByUser)
            .orderBy(stockIncome.INCOME_DATE.desc(), stockIncome.CREATED_AT.desc(), stockIncome.ID.desc())
            .limit(pageable.pageSize)
            .offset(pageable.offset.toInt())
            .fetch { record ->
                IncomeResponse(
                    id = record.get(stockIncome.EXTERNAL_ID)!!,
                    holdingId = record.get(stockHoldings.EXTERNAL_ID)!!,
                    ticker = record.get(stockHoldings.TICKER)!!,
                    holdingName = record.get(stockHoldings.NAME)!!,
                    holdingStatus = record.get(stockHoldings.STATUS)!!.literal,
                    walletId = record.get(wallets.EXTERNAL_ID)!!,
                    walletName = record.get(wallets.NAME)!!,
                    walletCurrency = record.get(wallets.CURRENCY)!!,
                    incomeDate = record.get(stockIncome.INCOME_DATE)!!,
                    type = record.get(stockIncome.INCOME_TYPE)!!,
                    grossAmount = record.get(stockIncome.GROSS_AMOUNT)!!,
                    tax = record.get(stockIncome.TAX)!!,
                    netAmount = record.get(stockIncome.NET_AMOUNT)!!,
                )
            }

        val total = dsl.fetchCount(
            dsl.select(stockIncome.ID)
                .from(stockIncome)
                .join(stockHoldings).on(stockHoldings.ID.eq(stockIncome.STOCK_HOLDING_ID))
                .join(wallets).on(wallets.ID.eq(stockHoldings.WALLET_ID))
                .where(ownedByUser)
        )

        return pagedModelOf(content, pageable, total.toLong())
    }

    fun findHoldings(userId: Long): List<IncomeHoldingResponse> =
        dsl.select(
            STOCK_HOLDINGS.EXTERNAL_ID,
            STOCK_HOLDINGS.TICKER,
            STOCK_HOLDINGS.NAME,
            STOCK_HOLDINGS.STATUS,
            WALLETS.EXTERNAL_ID,
            WALLETS.NAME,
            WALLETS.CURRENCY,
        )
            .from(STOCK_HOLDINGS)
            .join(WALLETS).on(WALLETS.ID.eq(STOCK_HOLDINGS.WALLET_ID))
            .where(WALLETS.USER_ID.eq(userId))
            .orderBy(WALLETS.NAME, WALLETS.ID, STOCK_HOLDINGS.TICKER, STOCK_HOLDINGS.ID)
            .fetch { record ->
                IncomeHoldingResponse(
                    id = record.get(STOCK_HOLDINGS.EXTERNAL_ID)!!,
                    walletId = record.get(WALLETS.EXTERNAL_ID)!!,
                    walletName = record.get(WALLETS.NAME)!!,
                    walletCurrency = record.get(WALLETS.CURRENCY)!!,
                    ticker = record.get(STOCK_HOLDINGS.TICKER)!!,
                    name = record.get(STOCK_HOLDINGS.NAME)!!,
                    status = record.get(STOCK_HOLDINGS.STATUS)!!.literal,
                )
            }
}
