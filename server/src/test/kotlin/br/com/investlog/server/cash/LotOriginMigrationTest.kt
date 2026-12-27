package br.com.investlog.server.cash

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.classpathResource
import br.com.investlog.server.createHoldingType
import br.com.investlog.server.createWallet
import br.com.investlog.server.post
import br.com.investlog.server.postStockHolding
import br.com.investlog.server.jooq.finances.enums.LotOrigin
import br.com.investlog.server.jooq.finances.tables.references.FUND_CONTRIBUTIONS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_LOTS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LotOriginMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    lateinit var reinvestedHoldingId: UUID
    lateinit var stockWalletId: UUID
    lateinit var movedStockWalletId: UUID
    lateinit var movedFundWalletId: UUID

    @BeforeAll
    fun setup() {
        val stockTypeId = createHoldingType("Origem Ação", "STOCKS")
        val fundTypeId = createHoldingType("Origem Fundo", "FUNDS")

        stockWalletId = createWallet("Origem Ações", "stocks")
        val sourceId = createStock(stockWalletId, stockTypeId, "ORIG3")
        reinvestedHoldingId = createStock(stockWalletId, stockTypeId, "DEST3")
        post(
            "/private/v1/reinvestments",
            """
            {
              "sourceKind":"STOCKS","sourceHoldingId":"$sourceId",
              "destinationKind":"STOCKS","destinationHoldingId":"$reinvestedHoldingId",
              "reinvestmentDate":"2024-02-01","quantity":2,"unitPrice":20
            }
            """.trimIndent(),
        )

        movedStockWalletId = createWallet("Origem Ações Destino", "stocks")
        post("/private/v1/wallets/$stockWalletId/moves", """{"destinationWalletId":"$movedStockWalletId","items":[{"holdingId":"$sourceId","quantity":3}]}""")

        val fundWalletId = createWallet("Origem Fundos", "funds")
        movedFundWalletId = createWallet("Origem Fundos Destino", "funds")
        val fundId = restTestClient.post()
            .uri("/private/v1/wallets/$fundWalletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """{"typeId":"$fundTypeId","name":"Fundo Origem","currentValue":500,
                "contribution":{"contributionDate":"2024-01-10","amount":500}}"""
            )
            .exchange()
            .returnResult<FundHoldingResponse>()
            .responseBody!!
            .id
        post("/private/v1/wallets/$fundWalletId/fund-holdings/$fundId/withdrawals", """{"resultDate":"2024-02-01","amount":100}""")
        restTestClient.post()
            .uri("/private/v1/wallets/$movedFundWalletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """{"typeId":"$fundTypeId","name":"Fundo Origem","currentValue":50,
                "contribution":{"contributionDate":"2024-01-11","amount":50}}"""
            )
            .exchange()
            .expectStatus().isCreated()
        post("/private/v1/wallets/$fundWalletId/moves", """{"destinationWalletId":"$movedFundWalletId","items":[{"holdingId":"$fundId"}]}""")

        dsl.update(STOCK_LOTS).set(STOCK_LOTS.ORIGIN, LotOrigin.PURCHASE).execute()
        dsl.update(FUND_CONTRIBUTIONS).set(FUND_CONTRIBUTIONS.ORIGIN, LotOrigin.PURCHASE).execute()
    }

    private fun createStock(walletId: UUID, stockTypeId: UUID, ticker: String): UUID =
        postStockHolding(walletId, stockTypeId, ticker, "2024-01-10", "10", "10", "20", name = "Holding $ticker").id

    private fun runMigration() {
        dsl.execute(classpathResource(MIGRATION_SQL))
    }

    private fun stockOrigins(walletId: UUID): Map<String, List<LotOrigin?>> =
        dsl.select(STOCK_HOLDINGS.TICKER, STOCK_LOTS.ORIGIN)
            .from(STOCK_LOTS)
            .join(STOCK_HOLDINGS).on(STOCK_HOLDINGS.ID.eq(STOCK_LOTS.STOCK_HOLDING_ID))
            .join(WALLETS).on(WALLETS.ID.eq(STOCK_HOLDINGS.WALLET_ID))
            .where(WALLETS.EXTERNAL_ID.eq(walletId))
            .orderBy(STOCK_LOTS.ID)
            .fetchGroups(STOCK_HOLDINGS.TICKER, STOCK_LOTS.ORIGIN)
            .mapKeys { (ticker, _) -> ticker!! }

    private fun fundOrigins(walletId: UUID): List<LotOrigin?> =
        dsl.select(FUND_CONTRIBUTIONS.ORIGIN)
            .from(FUND_CONTRIBUTIONS)
            .join(FUND_HOLDINGS).on(FUND_HOLDINGS.ID.eq(FUND_CONTRIBUTIONS.FUND_HOLDING_ID))
            .join(WALLETS).on(WALLETS.ID.eq(FUND_HOLDINGS.WALLET_ID))
            .where(WALLETS.EXTERNAL_ID.eq(walletId))
            .orderBy(FUND_CONTRIBUTIONS.ID)
            .fetch(FUND_CONTRIBUTIONS.ORIGIN)

    @Test
    fun `the migration tags reinvestment and move lots and leaves purchases alone, also on a second run`() {
        repeat(2) {
            runMigration()

            assertEquals(
                mapOf(
                    "ORIG3" to listOf(LotOrigin.PURCHASE),
                    "DEST3" to listOf(LotOrigin.PURCHASE, LotOrigin.REINVESTMENT),
                ),
                stockOrigins(stockWalletId),
            )
            assertEquals(mapOf("ORIG3" to listOf(LotOrigin.MOVE)), stockOrigins(movedStockWalletId))
            assertEquals(listOf(LotOrigin.PURCHASE, LotOrigin.MOVE), fundOrigins(movedFundWalletId))
        }
    }

    companion object {
        private const val MIGRATION_SQL = "db/changelog/changes/2026/10/25-1000-tag-lot-origins.sql"
    }
}
