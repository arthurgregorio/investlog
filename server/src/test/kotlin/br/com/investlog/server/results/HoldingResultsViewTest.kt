package br.com.investlog.server.results

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.finances.enums.ResultType
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_RESULTS
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_TYPES
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.finances.tables.references.WALLET_CASH_REPLAY
import br.com.investlog.server.jooq.finances.tables.records.ResultsRecord
import br.com.investlog.server.jooq.system.tables.references.USERS
import org.jooq.DSLContext
import org.jooq.TableField
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HoldingResultsViewTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dsl: DSLContext

    private var userId: Long = 0
    private var stockWalletId: Long = 0
    private var cryptoWalletId: Long = 0
    private var fundWalletId: Long = 0

    @BeforeAll
    fun setup() {
        userId = dsl.select(USERS.ID).from(USERS).where(USERS.EMAIL.eq("admin@admin.com")).fetchSingle(USERS.ID)!!
        stockWalletId = createWallet("Resultados Ações", WalletKind.STOCKS)
        cryptoWalletId = createWallet("Resultados Cripto", WalletKind.CRYPTO)
        fundWalletId = createWallet("Resultados Fundos", WalletKind.FUNDS)

        val stockHoldingId = dsl.insertInto(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.WALLET_ID, stockWalletId)
            .set(STOCK_HOLDINGS.HOLDING_TYPE_ID, dsl.select(HOLDING_TYPES.ID).from(HOLDING_TYPES).limit(1).fetchSingle(HOLDING_TYPES.ID))
            .set(STOCK_HOLDINGS.TICKER, "VIEW3")
            .set(STOCK_HOLDINGS.NAME, "Ação da visão")
            .returning(STOCK_HOLDINGS.ID)
            .fetchSingle()
            .id!!
        val cryptoHoldingId = dsl.insertInto(CRYPTO_HOLDINGS)
            .set(CRYPTO_HOLDINGS.WALLET_ID, cryptoWalletId)
            .set(CRYPTO_HOLDINGS.TICKER, "VIEW")
            .set(CRYPTO_HOLDINGS.NAME, "Moeda da visão")
            .returning(CRYPTO_HOLDINGS.ID)
            .fetchSingle()
            .id!!
        val fundHoldingId = dsl.insertInto(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.WALLET_ID, fundWalletId)
            .set(FUND_HOLDINGS.HOLDING_TYPE_ID, dsl.select(HOLDING_TYPES.ID).from(HOLDING_TYPES).limit(1).fetchSingle(HOLDING_TYPES.ID))
            .set(FUND_HOLDINGS.NAME, "Fundo da visão")
            .returning(FUND_HOLDINGS.ID)
            .fetchSingle()
            .id!!

        insertResult(RESULTS.STOCK_HOLDING_ID, stockHoldingId, BigDecimal("101.55"))
        insertResult(RESULTS.CRYPTO_HOLDING_ID, cryptoHoldingId, BigDecimal("202.25"))
        insertResult(RESULTS.FUND_HOLDING_ID, fundHoldingId, BigDecimal("303.10"))
    }

    @Test
    fun `each kind of holding appears once with its own wallet, name and ticker`() {
        val rows = dsl.selectFrom(HOLDING_RESULTS)
            .where(HOLDING_RESULTS.USER_ID.eq(userId))
            .orderBy(HOLDING_RESULTS.NET_AMOUNT)
            .fetch { record -> listOf(record.walletId, record.kind, record.holdingName, record.ticker, record.currency) }

        assertEquals(
            listOf(
                listOf(stockWalletId, WalletKind.STOCKS, "Ação da visão", "VIEW3", "BRL"),
                listOf(cryptoWalletId, WalletKind.CRYPTO, "Moeda da visão", "VIEW", "BRL"),
                listOf(fundWalletId, WalletKind.FUNDS, "Fundo da visão", null, "BRL"),
            ),
            rows,
        )
    }

    @Test
    fun `the replay returns the same rows as the definition it replaced, which the rollback restores`() {
        val wallets = listOf(stockWalletId, cryptoWalletId, fundWalletId)
        val current = wallets.map(::replay)

        runScript("db/changelog/changes/2026/12/21-1200-wallet-cash-replay-income.sql")
        val previous = wallets.map(::replay)
        runScript("db/changelog/changes/2026/12/26-1200-wallet-cash-replay-holding-results.sql")

        assertEquals(previous, current)
        assertEquals(listOf("101.55", "202.25", "303.10"), current.map { events -> events.single().last().toString() })
    }

    private fun createWallet(name: String, kind: WalletKind): Long = dsl.insertInto(WALLETS)
        .set(WALLETS.USER_ID, userId)
        .set(WALLETS.NAME, name)
        .set(WALLETS.KIND, kind)
        .set(WALLETS.CURRENCY, "BRL")
        .returning(WALLETS.ID)
        .fetchSingle()
        .id!!

    private fun insertResult(holdingColumn: TableField<ResultsRecord, Long?>, holdingId: Long, grossAmount: BigDecimal) {
        dsl.insertInto(RESULTS)
            .set(holdingColumn, holdingId)
            .set(RESULTS.RESULT_TYPE, ResultType.WITHDRAWAL)
            .set(RESULTS.RESULT_DATE, LocalDate.of(2024, 3, 1))
            .set(RESULTS.GROSS_AMOUNT, grossAmount)
            .set(RESULTS.COST_BASIS, BigDecimal.ONE)
            .execute()
    }

    private fun replay(walletId: Long): List<List<Any?>> =
        dsl.selectFrom(WALLET_CASH_REPLAY(walletId))
            .fetch { record -> record.intoList() }

    private fun runScript(resource: String) {
        dsl.execute(javaClass.classLoader.getResource(resource)!!.readText())
    }
}
