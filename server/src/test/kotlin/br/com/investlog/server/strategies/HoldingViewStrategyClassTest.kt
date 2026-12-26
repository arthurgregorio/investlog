package br.com.investlog.server.strategies

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_VALUED
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_TYPES
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STRATEGY_CLASSES
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.system.tables.references.USERS
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HoldingViewStrategyClassTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dsl: DSLContext

    private var userId: Long = 0
    private var strategyClassId: Long = 0

    @BeforeAll
    fun setup() {
        userId = dsl.select(USERS.ID).from(USERS).where(USERS.EMAIL.eq("admin@admin.com")).fetchSingle(USERS.ID)!!

        val holdingTypeId = dsl.select(HOLDING_TYPES.ID).from(HOLDING_TYPES).limit(1).fetchSingle(HOLDING_TYPES.ID)
        dsl.insertInto(STOCK_HOLDINGS)
            .set(STOCK_HOLDINGS.WALLET_ID, createWallet("Classe Ações", WalletKind.STOCKS))
            .set(STOCK_HOLDINGS.HOLDING_TYPE_ID, holdingTypeId)
            .set(STOCK_HOLDINGS.TICKER, "CLAS3")
            .set(STOCK_HOLDINGS.NAME, "Ação da classe")
            .set(STOCK_HOLDINGS.CLASS_TARGET_PERCENTAGE, BigDecimal("10"))
            .execute()
        dsl.insertInto(CRYPTO_HOLDINGS)
            .set(CRYPTO_HOLDINGS.WALLET_ID, createWallet("Classe Cripto", WalletKind.CRYPTO))
            .set(CRYPTO_HOLDINGS.TICKER, "CLAS")
            .set(CRYPTO_HOLDINGS.NAME, "Moeda da classe")
            .set(CRYPTO_HOLDINGS.CLASS_TARGET_PERCENTAGE, BigDecimal("20"))
            .execute()
        dsl.insertInto(FUND_HOLDINGS)
            .set(FUND_HOLDINGS.WALLET_ID, createWallet("Classe Fundos", WalletKind.FUNDS))
            .set(FUND_HOLDINGS.HOLDING_TYPE_ID, holdingTypeId)
            .set(FUND_HOLDINGS.NAME, "Fundo da classe")
            .set(FUND_HOLDINGS.CLASS_TARGET_PERCENTAGE, BigDecimal("30"))
            .execute()

        strategyClassId = dsl.select(STOCK_HOLDINGS.STRATEGY_CLASS_ID)
            .from(STOCK_HOLDINGS)
            .where(STOCK_HOLDINGS.TICKER.eq("CLAS3"))
            .fetchSingle(STOCK_HOLDINGS.STRATEGY_CLASS_ID)!!
    }

    @Test
    fun `holdings_overview carries the class and class target of each kind of holding`() {
        val rows = dsl.select(HOLDINGS_OVERVIEW.KIND, HOLDINGS_OVERVIEW.STRATEGY_CLASS_ID, HOLDINGS_OVERVIEW.CLASS_TARGET_PERCENTAGE)
            .from(HOLDINGS_OVERVIEW)
            .where(HOLDINGS_OVERVIEW.USER_ID.eq(userId))
            .orderBy(HOLDINGS_OVERVIEW.CLASS_TARGET_PERCENTAGE)
            .fetch { record -> Triple(record.value1(), record.value2(), record.value3()!!.toInt()) }

        assertEquals(expectedRows(), rows)
        assertEquals(
            "Não definida",
            dsl.select(STRATEGY_CLASSES.NAME).from(STRATEGY_CLASSES).where(STRATEGY_CLASSES.ID.eq(strategyClassId))
                .fetchSingle(STRATEGY_CLASSES.NAME),
        )
    }

    @Test
    fun `holdings_valued carries the same class and class target`() {
        val rows = dsl.select(HOLDINGS_VALUED.KIND, HOLDINGS_VALUED.STRATEGY_CLASS_ID, HOLDINGS_VALUED.CLASS_TARGET_PERCENTAGE)
            .from(HOLDINGS_VALUED)
            .where(HOLDINGS_VALUED.USER_ID.eq(userId))
            .orderBy(HOLDINGS_VALUED.CLASS_TARGET_PERCENTAGE)
            .fetch { record -> Triple(record.value1(), record.value2(), record.value3()!!.toInt()) }

        assertEquals(expectedRows(), rows)
    }

    private fun expectedRows() = listOf(
        Triple(WalletKind.STOCKS, strategyClassId, 10),
        Triple(WalletKind.CRYPTO, strategyClassId, 20),
        Triple(WalletKind.FUNDS, strategyClassId, 30),
    )

    private fun createWallet(name: String, kind: WalletKind): Long =
        dsl.insertInto(WALLETS)
            .set(WALLETS.USER_ID, userId)
            .set(WALLETS.NAME, name)
            .set(WALLETS.KIND, kind)
            .set(WALLETS.CURRENCY, "BRL")
            .returning(WALLETS.ID)
            .fetchSingle()
            .id!!
}
