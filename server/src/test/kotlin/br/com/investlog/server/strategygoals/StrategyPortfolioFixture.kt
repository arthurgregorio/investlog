package br.com.investlog.server.strategygoals

import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.ResultType
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.FUND_CONTRIBUTIONS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_TYPES
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_INCOME
import br.com.investlog.server.jooq.finances.tables.references.STOCK_LOTS
import br.com.investlog.server.jooq.finances.tables.references.STRATEGIES
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_CLASSES
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_MOVES
import br.com.investlog.server.jooq.system.tables.references.USERS
import br.com.investlog.server.walletmoves.rest.payloads.WalletMoveItemRequest
import br.com.investlog.server.walletmoves.rest.payloads.WalletMoveRequest
import br.com.investlog.server.walletmoves.services.WalletMoveService
import org.jooq.DSLContext
import org.jooq.impl.DSL
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class FixtureStrategy(val id: Long, val externalId: UUID, val classId: Long, val userId: Long)

data class FixtureWallet(val id: Long, val externalId: UUID, val userId: Long)

data class FixtureHolding(val id: Long, val externalId: UUID, val kind: WalletKind)

class StrategyPortfolioFixture(private val dsl: DSLContext, private val walletMoveService: WalletMoveService) {

    private var sequence = 0

    val adminId: Long
        get() = dsl.select(DSL.min(USERS.ID)).from(USERS).fetchSingle().value1()!!

    fun clear() {
        dsl.deleteFrom(WALLET_MOVES).execute()
        dsl.deleteFrom(WALLETS).execute()
        dsl.deleteFrom(STRATEGIES).where(STRATEGIES.IS_DEFAULT.isFalse).execute()
    }

    fun strategy(userId: Long = adminId): FixtureStrategy {
        val name = "Estratégia ${++sequence}"
        val strategy = dsl.insertInto(STRATEGIES)
            .set(STRATEGIES.USER_ID, userId)
            .set(STRATEGIES.NAME, name)
            .returning(STRATEGIES.ID, STRATEGIES.EXTERNAL_ID)
            .fetchSingle()
        val classId = dsl.insertInto(STRATEGY_CLASSES)
            .set(STRATEGY_CLASSES.STRATEGY_ID, strategy.id)
            .set(STRATEGY_CLASSES.NAME, "Classe")
            .set(STRATEGY_CLASSES.POSITION, 0)
            .returning(STRATEGY_CLASSES.ID)
            .fetchSingle()
            .id!!

        return FixtureStrategy(strategy.id!!, strategy.externalId!!, classId, userId)
    }

    fun wallet(kind: WalletKind = WalletKind.STOCKS, currency: String = "BRL", userId: Long = adminId): FixtureWallet {
        val wallet = dsl.insertInto(WALLETS)
            .set(WALLETS.USER_ID, userId)
            .set(WALLETS.NAME, "Carteira ${++sequence}")
            .set(WALLETS.KIND, kind)
            .set(WALLETS.CURRENCY, currency)
            .returning(WALLETS.ID, WALLETS.EXTERNAL_ID)
            .fetchSingle()

        return FixtureWallet(wallet.id!!, wallet.externalId!!, userId)
    }

    fun stock(
        wallet: FixtureWallet,
        strategy: FixtureStrategy?,
        quantity: String,
        price: String?,
        lotPrice: String = "10",
        ticker: String = "TICK${++sequence}",
    ): FixtureHolding {
        val holding = dsl.insertInto(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.WALLET_ID, wallet.id)
            .set(STOCK_HOLDINGS.HOLDING_TYPE_ID, holdingTypeId())
            .set(STOCK_HOLDINGS.TICKER, ticker)
            .set(STOCK_HOLDINGS.NAME, ticker)
            .set(STOCK_HOLDINGS.CURRENT_PRICE, price?.let(::BigDecimal))
            .returning(STOCK_HOLDINGS.ID, STOCK_HOLDINGS.EXTERNAL_ID)
            .fetchSingle()
            .let { record -> FixtureHolding(record.id!!, record.externalId!!, WalletKind.STOCKS) }

        lot(holding, quantity, lotPrice)
        strategy?.let { assign(holding, it) }

        return holding
    }

    fun fund(wallet: FixtureWallet, strategy: FixtureStrategy?, contributed: String, currentValue: String?): FixtureHolding {
        val holding = dsl.insertInto(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.WALLET_ID, wallet.id)
            .set(FUND_HOLDINGS.HOLDING_TYPE_ID, holdingTypeId())
            .set(FUND_HOLDINGS.NAME, "Fundo ${++sequence}")
            .set(FUND_HOLDINGS.CURRENT_VALUE, currentValue?.let(::BigDecimal))
            .returning(FUND_HOLDINGS.ID, FUND_HOLDINGS.EXTERNAL_ID)
            .fetchSingle()
            .let { record -> FixtureHolding(record.id!!, record.externalId!!, WalletKind.FUNDS) }

        contribute(holding, contributed)
        strategy?.let { assign(holding, it) }

        return holding
    }

    fun lot(holding: FixtureHolding, quantity: String, price: String): Long =
        dsl.insertInto(STOCK_LOTS)
            .set(STOCK_LOTS.STOCK_HOLDING_ID, holding.id)
            .set(STOCK_LOTS.LOT_DATE, LocalDate.of(2020, 1, 1))
            .set(STOCK_LOTS.QUANTITY, BigDecimal(quantity))
            .set(STOCK_LOTS.PRICE, BigDecimal(price))
            .returning(STOCK_LOTS.ID)
            .fetchSingle()
            .id!!

    fun deleteLot(lotId: Long) {
        dsl.deleteFrom(STOCK_LOTS).where(STOCK_LOTS.ID.eq(lotId)).execute()
    }

    fun changeLot(lotId: Long, quantity: String, price: String) {
        dsl.update(STOCK_LOTS)
            .set(STOCK_LOTS.QUANTITY, BigDecimal(quantity))
            .set(STOCK_LOTS.PRICE, BigDecimal(price))
            .where(STOCK_LOTS.ID.eq(lotId))
            .execute()
    }

    fun lotsOf(holding: FixtureHolding): List<Long> =
        dsl.select(STOCK_LOTS.ID)
            .from(STOCK_LOTS)
            .where(STOCK_LOTS.STOCK_HOLDING_ID.eq(holding.id))
            .orderBy(STOCK_LOTS.ID)
            .fetch { record -> record.value1()!! }

    fun contribute(holding: FixtureHolding, amount: String) {
        dsl.insertInto(FUND_CONTRIBUTIONS)
            .set(FUND_CONTRIBUTIONS.FUND_HOLDING_ID, holding.id)
            .set(FUND_CONTRIBUTIONS.CONTRIBUTION_DATE, LocalDate.of(2020, 1, 1))
            .set(FUND_CONTRIBUTIONS.AMOUNT, BigDecimal(amount))
            .execute()
    }

    fun price(holding: FixtureHolding, price: String?) {
        dsl.update(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.CURRENT_PRICE, price?.let(::BigDecimal))
            .where(STOCK_HOLDINGS.ID.eq(holding.id))
            .execute()
    }

    fun value(fund: FixtureHolding, currentValue: String) {
        dsl.update(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.CURRENT_VALUE, BigDecimal(currentValue))
            .where(FUND_HOLDINGS.ID.eq(fund.id))
            .execute()
    }

    fun assign(holding: FixtureHolding, strategy: FixtureStrategy) {
        val (table, id, classId) = when (holding.kind) {
            WalletKind.STOCKS -> Triple(STOCK_HOLDINGS, STOCK_HOLDINGS.ID, STOCK_HOLDINGS.STRATEGY_CLASS_ID)
            WalletKind.CRYPTO -> Triple(CRYPTO_HOLDINGS, CRYPTO_HOLDINGS.ID, CRYPTO_HOLDINGS.STRATEGY_CLASS_ID)
            WalletKind.FUNDS -> Triple(FUND_HOLDINGS, FUND_HOLDINGS.ID, FUND_HOLDINGS.STRATEGY_CLASS_ID)
        }

        dsl.update(table).set(classId, strategy.classId).where(id.eq(holding.id)).execute()
    }

    fun exit(holding: FixtureHolding, quantity: String?, cost: String, gross: String, fees: String = "0") {
        dsl.insertInto(RESULTS)
            .set(
                when (holding.kind) {
                    WalletKind.STOCKS -> RESULTS.STOCK_HOLDING_ID
                    WalletKind.CRYPTO -> RESULTS.CRYPTO_HOLDING_ID
                    WalletKind.FUNDS -> RESULTS.FUND_HOLDING_ID
                },
                holding.id,
            )
            .set(RESULTS.RESULT_TYPE, ResultType.WITHDRAWAL)
            .set(RESULTS.RESULT_DATE, LocalDate.of(2026, 12, 1))
            .set(RESULTS.QUANTITY, quantity?.let(::BigDecimal))
            .set(RESULTS.COST_BASIS, BigDecimal(cost))
            .set(RESULTS.GROSS_AMOUNT, BigDecimal(gross))
            .set(RESULTS.FEES, BigDecimal(fees))
            .execute()
    }

    fun complete(holding: FixtureHolding) {
        dsl.update(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.STATUS, HoldingStatus.COMPLETED)
            .where(STOCK_HOLDINGS.ID.eq(holding.id))
            .execute()
    }

    fun income(holding: FixtureHolding, net: String) {
        dsl.execute(
            "INSERT INTO finances.stock_income (stock_holding_id, income_type, income_date, gross_amount) " +
                "VALUES (${holding.id}, 'DIVIDEND', DATE '2026-12-01', $net)"
        )
    }

    fun deleteIncome(holding: FixtureHolding) {
        dsl.deleteFrom(STOCK_INCOME).where(STOCK_INCOME.STOCK_HOLDING_ID.eq(holding.id)).execute()
    }

    fun undoExits(holding: FixtureHolding) {
        dsl.deleteFrom(RESULTS).where(RESULTS.STOCK_HOLDING_ID.eq(holding.id)).execute()
        dsl.update(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.STATUS, HoldingStatus.ACTIVE)
            .where(STOCK_HOLDINGS.ID.eq(holding.id))
            .execute()
    }

    fun delete(holding: FixtureHolding) {
        when (holding.kind) {
            WalletKind.STOCKS -> dsl.deleteFrom(STOCK_HOLDINGS).where(STOCK_HOLDINGS.ID.eq(holding.id)).execute()
            WalletKind.CRYPTO -> dsl.deleteFrom(CRYPTO_HOLDINGS).where(CRYPTO_HOLDINGS.ID.eq(holding.id)).execute()
            WalletKind.FUNDS -> dsl.deleteFrom(FUND_HOLDINGS).where(FUND_HOLDINGS.ID.eq(holding.id)).execute()
        }
    }

    fun move(origin: FixtureWallet, destination: FixtureWallet, holding: FixtureHolding, quantity: String? = null): FixtureHolding {
        walletMoveService.move(
            origin.userId,
            origin.externalId,
            WalletMoveRequest(destination.externalId, listOf(WalletMoveItemRequest(holding.externalId, quantity?.let(::BigDecimal)))),
        )
        val destinationExternalId = dsl.select(WALLET_MOVES.DESTINATION_HOLDING_EXTERNAL_ID)
            .from(WALLET_MOVES)
            .orderBy(WALLET_MOVES.ID.desc())
            .limit(1)
            .fetchSingle()
            .value1()!!

        return find(holding.kind, destinationExternalId)
    }

    private fun find(kind: WalletKind, externalId: UUID): FixtureHolding {
        val (table, id, external) = when (kind) {
            WalletKind.STOCKS -> Triple(STOCK_HOLDINGS, STOCK_HOLDINGS.ID, STOCK_HOLDINGS.EXTERNAL_ID)
            WalletKind.CRYPTO -> Triple(CRYPTO_HOLDINGS, CRYPTO_HOLDINGS.ID, CRYPTO_HOLDINGS.EXTERNAL_ID)
            WalletKind.FUNDS -> Triple(FUND_HOLDINGS, FUND_HOLDINGS.ID, FUND_HOLDINGS.EXTERNAL_ID)
        }

        return FixtureHolding(dsl.select(id).from(table).where(external.eq(externalId)).fetchSingle().value1()!!, externalId, kind)
    }

    private fun holdingTypeId(): Long =
        dsl.select(DSL.min(HOLDING_TYPES.ID)).from(HOLDING_TYPES).fetchSingle().value1()!!
}
