package br.com.investlog.server.cash

import br.com.investlog.server.cashOf
import br.com.investlog.server.status
import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.assertAmount
import br.com.investlog.server.create
import br.com.investlog.server.createHoldingType
import br.com.investlog.server.createWallet
import br.com.investlog.server.exchange
import br.com.investlog.server.expectDetail
import br.com.investlog.server.ledger
import br.com.investlog.server.wallet
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.jooq.finances.tables.references.CASH_WITHDRAWALS
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CashGuardControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dsl: DSLContext

    lateinit var stockTypeId: UUID
    lateinit var cryptoTypeId: UUID
    lateinit var fundTypeId: UUID

    @BeforeAll
    fun setup() {
        stockTypeId = createHoldingType("Guarda Ação", "STOCKS")
        cryptoTypeId = createHoldingType("Guarda Cripto", "CRYPTO")
        fundTypeId = createHoldingType("Guarda Fundo", "FUNDS")
    }

    @Test
    fun `a stock purchase dated before cash was sent on is refused`() {
        val walletId = createWallet("Guarda Compra")
        val holdingId = createStockHolding(walletId, "PETR4", "2024-01-10", "10", "8")
        spendSaleMoney(walletId, "stock-holdings", holdingId)

        val detail = refused(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/stock-holdings/$holdingId/lots",
            """{"lotDate":"2024-03-01","quantity":5,"price":10}""",
        )

        assertEquals(refusalFor("Guarda Compra", "02/03/2024"), detail)
        refused(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/stock-holdings",
            stockBody("VALE3", "2024-03-01", "5", "10"),
        )
        assertEquals(1, holdingCount(walletId))
        assertEquals(1, ledger(walletId).count { row -> row["type"] == "PURCHASE" })
        assertAmount("0", cashOf(walletId))
    }

    @Test
    fun `raising a purchase or moving it before cash was sent on is refused`() {
        val walletId = createWallet("Guarda Edição")
        val holdingId = createStockHolding(walletId, "ITUB4", "2024-01-10", "10", "8")
        spendSaleMoney(walletId, "stock-holdings", holdingId)
        val lotId = addLot(walletId, "stock-holdings", holdingId, "2024-04-01", "5", "10")

        refused(
            HttpMethod.PATCH,
            "/private/v1/wallets/$walletId/stock-holdings/$holdingId/lots/$lotId",
            """{"lotDate":"2024-03-01"}""",
        )

        assertEquals("2024-04-01", ledger(walletId).single { row -> row["id"] == lotId.toString() }["date"])
    }

    @Test
    fun `raising the amount of a purchase that cash already sent on paid for is refused`() {
        val walletId = createWallet("Guarda Valor")
        val holdingId = createStockHolding(walletId, "BBDC4", "2024-01-10", "10", "8")
        sell(walletId, "stock-holdings", holdingId)
        val lotId = addLot(walletId, "stock-holdings", holdingId, "2024-03-01", "1", "10")
        assertEquals(201, withdrawToBank(walletId, "2024-03-02", "70"))

        val detail = refused(
            HttpMethod.PATCH,
            "/private/v1/wallets/$walletId/stock-holdings/$holdingId/lots/$lotId",
            """{"lotDate":"2024-03-01","quantity":2}""",
        )

        assertEquals(refusalFor("Guarda Valor", "02/03/2024"), detail)
        assertAmount("1", BigDecimal(ledger(walletId).single { row -> row["id"] == lotId.toString() }["quantity"].toString()))
        assertAmount("0", cashOf(walletId))
    }

    @Test
    fun `raising the amount of a contribution that cash already sent on paid for is refused`() {
        val walletId = createWallet("Guarda Aporte", "funds")
        val holdingId = createFundHolding(walletId, "Fundo Aporte", "2024-01-10", "100")
        assertEquals(
            201,
            status(
                HttpMethod.POST,
                "/private/v1/wallets/$walletId/fund-holdings/$holdingId/withdrawals",
                """{"resultDate":"2024-03-01","amount":80}""",
            ),
        )
        val contributionId = addContribution(walletId, holdingId, "2024-03-01", "10")
        assertEquals(201, withdrawToBank(walletId, "2024-03-02", "70"))

        val detail = refused(
            HttpMethod.PATCH,
            "/private/v1/wallets/$walletId/fund-holdings/$holdingId/contributions/$contributionId",
            """{"contributionDate":"2024-03-01","amount":20}""",
        )

        assertEquals(refusalFor("Guarda Aporte", "02/03/2024"), detail)
        assertAmount("10", BigDecimal(ledger(walletId).single { row -> row["id"] == contributionId.toString() }["amount"].toString()))
        assertAmount("0", cashOf(walletId))
    }

    @Test
    fun `crypto purchases dated before cash was sent on are refused`() {
        val walletId = createWallet("Guarda Cripto", "crypto")
        val holdingId = createCryptoHolding(walletId, "BTC", "2024-01-10", "10", "8")
        spendSaleMoney(walletId, "crypto-holdings", holdingId)
        val lotId = addLot(walletId, "crypto-holdings", holdingId, "2024-04-01", "1", "10")

        refused(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/crypto-holdings/$holdingId/lots",
            """{"lotDate":"2024-03-01","quantity":5,"price":10}""",
        )
        refused(
            HttpMethod.PATCH,
            "/private/v1/wallets/$walletId/crypto-holdings/$holdingId/lots/$lotId",
            """{"lotDate":"2024-03-01"}""",
        )
        refused(HttpMethod.POST, "/private/v1/wallets/$walletId/crypto-holdings", cryptoBody("ETH", "2024-03-01", "5", "10"))
        refused(HttpMethod.DELETE, "/private/v1/wallets/$walletId/crypto-holdings/$holdingId")

        assertAmount("0", cashOf(walletId))
        assertEquals(1, holdingCount(walletId))
    }

    @Test
    fun `fund contributions dated before cash was sent on are refused`() {
        val walletId = createWallet("Guarda Fundo", "funds")
        val holdingId = createFundHolding(walletId, "Fundo Guardado", "2024-01-10", "100")
        assertEquals(
            201,
            status(
                HttpMethod.POST,
                "/private/v1/wallets/$walletId/fund-holdings/$holdingId/withdrawals",
                """{"resultDate":"2024-03-01","amount":80}""",
            ),
        )
        assertEquals(201, withdrawToBank(walletId, "2024-03-02", "80"))
        val contributionId = addContribution(walletId, holdingId, "2024-04-01", "10")

        refused(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/fund-holdings/$holdingId/contributions",
            """{"contributionDate":"2024-03-01","amount":50}""",
        )
        refused(
            HttpMethod.PATCH,
            "/private/v1/wallets/$walletId/fund-holdings/$holdingId/contributions/$contributionId",
            """{"contributionDate":"2024-03-01"}""",
        )
        refused(HttpMethod.POST, "/private/v1/wallets/$walletId/fund-holdings", fundBody("Outro", "2024-03-01", "50"))
        refused(HttpMethod.DELETE, "/private/v1/wallets/$walletId/fund-holdings/$holdingId")

        assertAmount("0", cashOf(walletId))
        assertEquals(1, holdingCount(walletId))
    }

    @Test
    fun `deleting a holding whose sale money was sent on is refused`() {
        val walletId = createWallet("Guarda Exclusão")
        val holdingId = createStockHolding(walletId, "WEGE3", "2024-01-10", "10", "8")
        spendSaleMoney(walletId, "stock-holdings", holdingId)

        val detail = refused(HttpMethod.DELETE, "/private/v1/wallets/$walletId/stock-holdings/$holdingId")

        assertEquals(refusalFor("Guarda Exclusão", "02/03/2024"), detail)
        assertEquals(1, holdingCount(walletId))
        assertAmount("0", cashOf(walletId))
    }

    @Test
    fun `deleting a wallet that funded another one is refused`() {
        val originId = createWallet("Guarda Financiadora")
        val destinationId = createWallet("Guarda Financiada")
        val holdingId = createStockHolding(originId, "SUZB3", "2024-01-10", "10", "8")
        sell(originId, "stock-holdings", holdingId)
        transfer(originId, destinationId, "2024-03-02", "80")
        assertEquals(201, withdrawToBank(destinationId, "2024-03-03", "80"))

        val detail = refused(HttpMethod.DELETE, "/private/v1/wallets/$originId")

        assertEquals(refusalFor("Guarda Financiada", "03/03/2024"), detail)
        assertEquals(200, status(HttpMethod.GET, "/private/v1/wallets/$originId/detail"))
        assertAmount("0", cashOf(destinationId))
    }

    @Test
    fun `moving a whole holding whose purchases would spend cash already sent on is refused`() {
        val originId = createWallet("Guarda Mudança Origem")
        val destinationId = createWallet("Guarda Mudança Destino")
        val funding = createStockHolding(destinationId, "BBAS3", "2024-01-10", "10", "8")
        sell(destinationId, "stock-holdings", funding)
        assertEquals(201, withdrawToBank(destinationId, "2024-03-10", "80"))
        val movedId = createStockHolding(originId, "B3SA3", "2024-03-05", "5", "10")

        val detail = refused(HttpMethod.POST, "/private/v1/wallets/$originId/moves", moveBody(destinationId, movedId))

        assertEquals(refusalFor("Guarda Mudança Destino", "10/03/2024"), detail)
        assertEquals(1, holdingCount(originId))
        assertAmount("0", cashOf(destinationId))
    }

    @Test
    fun `a wallet that is already short still accepts writes that do not worsen it`() {
        val walletId = createWallet("Guarda Negativa")
        val otherWalletId = createWallet("Guarda Negativa Destino")
        val holdingId = createStockHolding(walletId, "ABEV3", "2024-01-10", "10", "8")
        sell(walletId, "stock-holdings", holdingId, quantity = "5")
        overdraw(walletId, "100")
        assertAmount("-60", cashOf(walletId))

        val lotId = addLot(walletId, "stock-holdings", holdingId, "2024-04-01", "5", "10")
        assertEquals(
            200,
            status(
                HttpMethod.PATCH,
                "/private/v1/wallets/$walletId/stock-holdings/$holdingId/lots/$lotId",
                """{"lotDate":"2024-05-01","quantity":6}""",
            ),
        )
        val plainId = createStockHolding(walletId, "RADL3", "2024-02-01", "1", "10")
        assertEquals(201, status(HttpMethod.POST, "/private/v1/wallets/$walletId/moves", moveBody(otherWalletId, plainId)))
        assertEquals(204, status(HttpMethod.DELETE, "/private/v1/wallets/$otherWalletId/stock-holdings/$plainId"))
        assertEquals(
            201,
            status(
                HttpMethod.POST,
                "/private/v1/wallets/$walletId/stock-holdings/$holdingId/income",
                """{"incomeDate":"2024-03-01","type":"DIVIDEND","grossAmount":10}""",
            ),
        )
        val incomeId = ledger(walletId).single { row -> row["type"] == "INCOME" }["id"]
        assertEquals(
            204,
            status(
                HttpMethod.PUT,
                "/private/v1/wallets/$walletId/stock-holdings/$holdingId/income/$incomeId",
                """{"incomeDate":"2024-03-01","type":"DIVIDEND","grossAmount":30}""",
            ),
        )

        assertAmount("-30", cashOf(walletId))
        refused(HttpMethod.DELETE, "/private/v1/wallets/$walletId/stock-holdings/$holdingId")
    }

    @Test
    fun `a purchase that would spend the cash a sale's charges need is refused`() {
        val walletId = createWallet("Guarda Taxas")
        val holdingId = createStockHolding(walletId, "EMBR3", "2024-01-10", "10", "8")
        sell(walletId, "stock-holdings", holdingId, quantity = "5")
        chargedSale(walletId, holdingId, "2024-04-01", "30")

        val detail = refused(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/stock-holdings/$holdingId/lots",
            """{"lotDate":"2024-03-15","quantity":2,"price":10}""",
        )

        assertEquals(
            "Essa operação deixaria o caixa da carteira Guarda Taxas insuficiente em 01/04/2024. " +
                "Exclua antes o resgate dessa data.",
            detail,
        )
        assertAmount("18", cashOf(walletId))
    }

    @Test
    fun `a wallet with an old uncovered sale that has since recovered can still transfer and withdraw`() {
        val walletId = createWallet("Guarda Recuperada")
        val destinationId = createWallet("Guarda Recuperada Destino")
        val holdingId = createStockHolding(walletId, "LREN3", "2024-01-10", "20", "8")
        sell(walletId, "stock-holdings", holdingId, quantity = "1")
        chargedSale(walletId, holdingId, "2024-04-01", "8")
        makeSaleUncovered(holdingId, "2024-04-01", "48")
        sell(walletId, "stock-holdings", holdingId, quantity = "10", date = "2024-05-01")
        assertAmount("48", cashOf(walletId))

        transfer(walletId, destinationId, "2024-06-01", "20")
        assertEquals(201, withdrawToBank(walletId, "2024-06-02", "20"))

        val detail = exchange(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/cash-withdrawals",
            """{"withdrawalDate":"2024-03-10","amount":5}""",
        ).expectStatus().isBadRequest()
        detail.expectDetail(strandedBy("o resgate", "01/04/2024"))
        assertAmount("8", cashOf(walletId))
    }

    @Test
    fun `a transfer or bank withdrawal that leaves a later one short names it and its date`() {
        val walletId = createWallet("Guarda Posterior")
        val destinationId = createWallet("Guarda Posterior Destino")
        val holdingId = createStockHolding(walletId, "CSNA3", "2024-01-10", "10", "8")
        sell(walletId, "stock-holdings", holdingId)
        assertEquals(201, withdrawToBank(walletId, "2024-07-21", "60"))

        exchange(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/cash-withdrawals",
            """{"withdrawalDate":"2024-03-01","amount":30}""",
        ).expectStatus().isBadRequest().expectDetail(strandedBy("a transferência ou o saque", "21/07/2024"))
        exchange(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/cash-transfers",
            """{"destinationWalletId":"$destinationId","transferDate":"2024-03-01","amount":30}""",
        ).expectStatus().isBadRequest().expectDetail(strandedBy("a transferência ou o saque", "21/07/2024"))
        exchange(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/cash-withdrawals",
            """{"withdrawalDate":"2024-03-01","amount":90}""",
        ).expectStatus().isBadRequest().expectDetail("Maior que o caixa disponível em 01/03/2024 (R$ 80,00)")
        exchange(
            HttpMethod.POST,
            "/private/v1/wallets/$walletId/cash-transfers",
            """{"destinationWalletId":"$destinationId","transferDate":"2024-03-01","amount":90}""",
        ).expectStatus().isBadRequest().expectDetail("Maior que o caixa disponível em 01/03/2024 (R$ 80,00)")

        assertAmount("20", cashOf(walletId))
        assertAmount("0", cashOf(destinationId))
    }

    private fun strandedBy(operation: String, date: String) =
        "Essa saída deixaria sem caixa $operation de $date. Use um valor menor ou uma data posterior."

    private fun chargedSale(walletId: UUID, holdingId: UUID, date: String, fees: String) {
        assertEquals(
            201,
            status(
                HttpMethod.POST,
                "/private/v1/wallets/$walletId/stock-holdings/$holdingId/withdrawals",
                """{"resultDate":"$date","quantity":1,"unitPrice":8,"fees":$fees}""",
            ),
        )
    }

    private fun makeSaleUncovered(holdingId: UUID, date: String, fees: String) {
        dsl.update(RESULTS)
            .set(RESULTS.FEES, BigDecimal(fees))
            .where(
                RESULTS.STOCK_HOLDING_ID.eq(
                    dsl.select(STOCK_HOLDINGS.ID).from(STOCK_HOLDINGS).where(STOCK_HOLDINGS.EXTERNAL_ID.eq(holdingId))
                        .fetchSingle(STOCK_HOLDINGS.ID)
                )
            )
            .and(RESULTS.RESULT_DATE.eq(LocalDate.parse(date)))
            .execute()
    }

    private fun refusalFor(walletName: String, date: String) =
        "Essa operação deixaria o caixa da carteira $walletName insuficiente em $date. " +
            "Exclua antes a transferência ou o saque dessa data."

    private fun refused(method: HttpMethod, uri: String, body: String? = null): String {
        val problem = exchange(method, uri, body)
            .expectStatus().isEqualTo(409)
            .returnResult<Map<String, Any?>>()
            .responseBody!!

        return problem["detail"] as String
    }

    private fun spendSaleMoney(walletId: UUID, holdingPath: String, holdingId: UUID) {
        sell(walletId, holdingPath, holdingId)
        assertEquals(201, withdrawToBank(walletId, "2024-03-02", "80"))
    }

    private fun sell(
        walletId: UUID,
        holdingPath: String,
        holdingId: UUID,
        quantity: String = "10",
        date: String = "2024-03-01",
    ) {
        assertEquals(
            201,
            status(
                HttpMethod.POST,
                "/private/v1/wallets/$walletId/$holdingPath/$holdingId/withdrawals",
                """{"resultDate":"$date","quantity":$quantity,"unitPrice":8}""",
            ),
        )
    }

    private fun overdraw(walletId: UUID, amount: String) {
        dsl.insertInto(CASH_WITHDRAWALS)
            .set(
                CASH_WITHDRAWALS.WALLET_ID,
                dsl.select(WALLETS.ID).from(WALLETS).where(WALLETS.EXTERNAL_ID.eq(walletId)).fetchSingle(WALLETS.ID),
            )
            .set(CASH_WITHDRAWALS.WITHDRAWAL_DATE, LocalDate.parse("2024-03-02"))
            .set(CASH_WITHDRAWALS.AMOUNT, BigDecimal(amount))
            .execute()
    }

    private fun transfer(originId: UUID, destinationId: UUID, date: String, amount: String) {
        assertEquals(
            201,
            status(
                HttpMethod.POST,
                "/private/v1/wallets/$originId/cash-transfers",
                """{"destinationWalletId":"$destinationId","transferDate":"$date","amount":$amount}""",
            ),
        )
    }

    private fun withdrawToBank(walletId: UUID, date: String, amount: String): Int = status(
        HttpMethod.POST,
        "/private/v1/wallets/$walletId/cash-withdrawals",
        """{"withdrawalDate":"$date","amount":$amount}""",
    )

    private fun moveBody(destinationId: UUID, holdingId: UUID) =
        """{"destinationWalletId":"$destinationId","items":[{"holdingId":"$holdingId"}]}"""

    private fun stockBody(ticker: String, lotDate: String, quantity: String, price: String) =
        """{"typeId":"$stockTypeId","ticker":"$ticker","currentPrice":10,"lot":{"lotDate":"$lotDate","quantity":$quantity,"price":$price}}"""

    private fun cryptoBody(ticker: String, lotDate: String, quantity: String, price: String) =
        """{"typeId":"$cryptoTypeId","ticker":"$ticker","currentPrice":10,"lot":{"lotDate":"$lotDate","quantity":$quantity,"price":$price}}"""

    private fun fundBody(name: String, date: String, amount: String) =
        """{"typeId":"$fundTypeId","name":"$name","currentValue":$amount,"contribution":{"contributionDate":"$date","amount":$amount}}"""

    private fun createStockHolding(walletId: UUID, ticker: String, lotDate: String, quantity: String, price: String): UUID =
        create<StockHoldingResponse>("/private/v1/wallets/$walletId/stock-holdings", stockBody(ticker, lotDate, quantity, price)).id

    private fun createCryptoHolding(walletId: UUID, ticker: String, lotDate: String, quantity: String, price: String): UUID =
        create<CryptoHoldingResponse>("/private/v1/wallets/$walletId/crypto-holdings", cryptoBody(ticker, lotDate, quantity, price)).id

    private fun createFundHolding(walletId: UUID, name: String, date: String, amount: String): UUID =
        create<FundHoldingResponse>("/private/v1/wallets/$walletId/fund-holdings", fundBody(name, date, amount)).id

    private fun addLot(
        walletId: UUID,
        holdingPath: String,
        holdingId: UUID,
        lotDate: String,
        quantity: String,
        price: String,
    ): UUID = childIdOf(
        "/private/v1/wallets/$walletId/$holdingPath/$holdingId/lots",
        """{"lotDate":"$lotDate","quantity":$quantity,"price":$price}""",
    )

    private fun addContribution(walletId: UUID, holdingId: UUID, date: String, amount: String): UUID = childIdOf(
        "/private/v1/wallets/$walletId/fund-holdings/$holdingId/contributions",
        """{"contributionDate":"$date","amount":$amount}""",
    )

    private fun childIdOf(uri: String, body: String): UUID =
        UUID.fromString(create<Map<String, Any?>>(uri, body)["id"] as String)

    private fun holdingCount(walletId: UUID): Int = dsl.fetchCount(
        dsl.selectFrom(br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW)
            .where(
                br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW.WALLET_ID.eq(
                    dsl.select(WALLETS.ID).from(WALLETS).where(WALLETS.EXTERNAL_ID.eq(walletId)).fetchSingle(WALLETS.ID)
                )
            )
    )
}
