package br.com.investlog.server.results

import br.com.investlog.server.assertAmount
import br.com.investlog.server.cashOf
import br.com.investlog.server.createFundHolding
import br.com.investlog.server.createWallet
import br.com.investlog.server.exchange
import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryType
import br.com.investlog.server.holdingledger.exitsOf
import br.com.investlog.server.holdingledger.contributionsOf
import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.expectDetail
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.postCryptoHolding
import br.com.investlog.server.postStockHolding
import br.com.investlog.server.wallet
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WithdrawalControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    lateinit var stocksWalletId: UUID
    lateinit var fundsWalletId: UUID
    lateinit var stockTypeId: UUID
    lateinit var fundTypeId: UUID
    lateinit var petrobrasHoldingId: UUID

    @BeforeAll
    fun setup() {
        stockTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Ação ON","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id

        fundTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Fundos Imobiliários","kinds":["FUNDS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id
    }

    @BeforeEach
    fun startFromAnEmptyPortfolio() {
        testDsl.truncate(WALLETS).cascade().execute()
        stocksWalletId = createWallet("Stocks Wallet", "stocks")
        fundsWalletId = createWallet("Funds Wallet", "funds")
        petrobrasHoldingId = createStockHolding("PETR4", "100", "35.00", "38.50")
    }

    private fun createStockHolding(
        ticker: String,
        quantity: String,
        price: String,
        currentPrice: String,
    ): UUID =
        postStockHolding(stocksWalletId, stockTypeId, ticker, "2024-01-15", quantity, price, currentPrice, "Holding $ticker").id

    private fun withdrawFromStock(holdingId: UUID, body: String) =
        exchange(HttpMethod.POST, "/private/v1/wallets/$stocksWalletId/stock-holdings/$holdingId/withdrawals", body)

    private fun createCryptoHolding(walletId: UUID, ticker: String, quantity: String, price: String): UUID =
        postCryptoHolding(walletId, ticker, "2024-01-15", quantity, price, price, "Holding $ticker").id

    private fun withdrawFromCrypto(walletId: UUID, holdingId: UUID, body: String) =
        exchange(HttpMethod.POST, "/private/v1/wallets/$walletId/crypto-holdings/$holdingId/withdrawals", body)

    private fun deleteCryptoWithdrawal(walletId: UUID, holdingId: UUID, resultId: UUID) =
        exchange(HttpMethod.DELETE, "/private/v1/wallets/$walletId/crypto-holdings/$holdingId/withdrawals/$resultId")

    private fun withdrawFromFund(holdingId: UUID, body: String) =
        exchange(HttpMethod.POST, "/private/v1/wallets/$fundsWalletId/fund-holdings/$holdingId/withdrawals", body)

    private fun deleteStockWithdrawal(holdingId: UUID, resultId: UUID) =
        exchange(HttpMethod.DELETE, "/private/v1/wallets/$stocksWalletId/stock-holdings/$holdingId/withdrawals/$resultId")

    private fun deleteFundWithdrawal(holdingId: UUID, resultId: UUID) =
        exchange(HttpMethod.DELETE, "/private/v1/wallets/$fundsWalletId/fund-holdings/$holdingId/withdrawals/$resultId")

    private fun countResults(): Int = dsl.fetchCount(dsl.selectFrom(RESULTS))

    private fun latestResult() = dsl.selectFrom(RESULTS).orderBy(RESULTS.ID.desc()).limit(1).fetchSingle()

    @Test
    fun `a partial withdrawal reduces the position, leaves it ACTIVE and stores average cost`() {

        withdrawFromStock(
            petrobrasHoldingId,
            """{"resultDate":"2026-09-19","quantity":40,"unitPrice":50.00,"fees":0,"taxes":0}""",
        ).expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$stocksWalletId&search=PETR4")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].quantity").isEqualTo(60)
            .jsonPath("$.content[0].costBasis").isEqualTo(2100.0)

        val result = latestResult()
        assertEquals(0, BigDecimal("2000").compareTo(result.grossAmount))
        assertEquals(0, BigDecimal("1400").compareTo(result.costBasis))
    }

    @Test
    fun `withdrawing the full remaining position completes it and drops it from every total`() {

        withdrawFromStock(
            petrobrasHoldingId,
            """{"resultDate":"2026-09-19","quantity":40,"unitPrice":50.00,"fees":0,"taxes":0}""",
        ).expectStatus().isCreated()

        withdrawFromStock(
            petrobrasHoldingId,
            """{"resultDate":"2026-09-19","quantity":60,"unitPrice":50.00}""",
        ).expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$stocksWalletId&search=PETR4")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(0)

        val emptied = wallet(stocksWalletId)
        assertEquals(0, emptied.holdingCount)
        assertAmount("0", emptied.totalInvested)

        restTestClient.get()
            .uri("/private/v1/overview")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.totalCostBasis").isEqualTo(0)
    }

    @Test
    fun `withdrawing from an already completed holding is rejected and writes nothing`() {

        withdrawFromStock(
            petrobrasHoldingId,
            """{"resultDate":"2026-09-19","quantity":100,"unitPrice":50.00}""",
        ).expectStatus().isCreated()
        val resultsBefore = countResults()

        withdrawFromStock(
            petrobrasHoldingId,
            """{"resultDate":"2026-09-19","quantity":1,"unitPrice":50.00}""",
        ).expectStatus().isBadRequest()
            .expectDetail("Este investimento já foi totalmente resgatado")

        assertEquals(resultsBefore, countResults())
    }

    @Test
    fun `withdrawing more than the remaining quantity is rejected and writes nothing`() {

        val holdingId = createStockHolding("VALE3", "10", "20.00", "25.00")
        val resultsBefore = countResults()

        withdrawFromStock(
            holdingId,
            """{"resultDate":"2026-09-19","quantity":11,"unitPrice":25.00}""",
        ).expectStatus().isBadRequest()
            .expectDetail("A quantidade resgatada não pode ser maior que a quantidade restante de 10")

        assertEquals(resultsBefore, countResults())

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$stocksWalletId&search=VALE3")
            .exchange()
            .expectBody()
            .jsonPath("$.content[0].quantity").isEqualTo(10)
    }

    @Test
    fun `a withdrawal with no fees and no taxes stores zero for both`() {

        val holdingId = createStockHolding("ITUB4", "10", "10.00", "12.00")

        withdrawFromStock(
            holdingId,
            """{"resultDate":"2026-09-19","quantity":5,"unitPrice":12.00}""",
        ).expectStatus().isCreated()

        val result = latestResult()
        assertEquals(0, BigDecimal.ZERO.compareTo(result.fees))
        assertEquals(0, BigDecimal.ZERO.compareTo(result.taxes))
    }

    @Test
    fun `gross 10 with fees 1 taxes 2 and cost basis 5 stores net 7 and profit 2`() {

        val holdingId = createStockHolding("BBAS3", "10", "0.50", "1.00")

        withdrawFromStock(
            holdingId,
            """{"resultDate":"2026-09-19","quantity":10,"unitPrice":1.00,"fees":1,"taxes":2}""",
        ).expectStatus().isCreated()

        val result = latestResult()
        assertEquals(0, BigDecimal("10").compareTo(result.grossAmount))
        assertEquals(0, BigDecimal("5").compareTo(result.costBasis))
        assertEquals(0, BigDecimal("7").compareTo(result.netAmount))
        assertEquals(0, BigDecimal("2").compareTo(result.profit))
    }

    @Test
    fun `a fund withdrawal reduces current value and records a proportional cost basis`() {

        val holdingId = createFundHolding(fundsWalletId, fundTypeId, "Tesouro IPCA+", "5000.00", "10000.00")

        withdrawFromFund(holdingId, """{"resultDate":"2026-09-19","amount":2500.00}""")
            .expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/wallets/$fundsWalletId/fund-holdings/$holdingId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.currentValue").isEqualTo(7500.0)

        assertEquals(0, BigDecimal("1250").compareTo(latestResult().costBasis))
    }

    @Test
    fun `a fund withdrawal larger than the current value is rejected and writes nothing`() {

        val holdingId = createFundHolding(fundsWalletId, fundTypeId, "Fundo Pequeno", "1000.00", "1200.00")
        val resultsBefore = countResults()

        withdrawFromFund(holdingId, """{"resultDate":"2026-09-19","amount":1500.00}""")
            .expectStatus().isBadRequest()
            .expectDetail("O valor resgatado não pode ser maior que o valor atual do fundo, de 1200.00")

        assertEquals(resultsBefore, countResults())

        restTestClient.get()
            .uri("/private/v1/wallets/$fundsWalletId/fund-holdings/$holdingId")
            .exchange()
            .expectBody()
            .jsonPath("$.currentValue").isEqualTo(1200.0)
    }

    @Test
    fun `the results endpoint returns recorded results with holding and wallet labels`() {

        withdrawFromStock(
            petrobrasHoldingId,
            """{"resultDate":"2026-09-19","quantity":40,"unitPrice":50.00}""",
        ).expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/results")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(countResults())
            .jsonPath("$.content[0].holdingName").exists()
            .jsonPath("$.content[0].kind").exists()
            .jsonPath("$.content[0].walletName").exists()
            .jsonPath("$.content[0].resultType").isEqualTo("WITHDRAWAL")
    }

    @Test
    fun `a stock holding's detail response lists its withdrawals alongside its lots`() {

        val holdingId = createStockHolding("WEGE3", "20", "40.00", "45.00")

        withdrawFromStock(
            holdingId,
            """{"resultDate":"2026-09-19","quantity":8,"unitPrice":45.00,"fees":1,"taxes":2}""",
        ).expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/wallets/$stocksWalletId/stock-holdings/$holdingId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.movementCount").isEqualTo(2)
            .jsonPath("$.firstPurchaseDate").isEqualTo("2024-01-15")

        val withdrawal = restTestClient.exitsOf(stocksWalletId, "stock", holdingId).single()

        assertAmount("8", withdrawal.quantity)
        assertAmount("360", withdrawal.grossAmount)
        assertAmount("1", withdrawal.fees)
        assertAmount("2", withdrawal.taxes)
        assertAmount("357", withdrawal.netAmount)
    }

    @Test
    fun `a stock holding with no withdrawals has no realized profit`() {

        val holdingId = createStockHolding("TAEE11", "5", "30.00", "32.00")

        restTestClient.get()
            .uri("/private/v1/wallets/$stocksWalletId/stock-holdings/$holdingId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.movementCount").isEqualTo(1)
            .jsonPath("$.realizedProfit").isEqualTo(null)
    }

    @Test
    fun `a fund holding's ledger lists its withdrawals alongside its contributions`() {

        val holdingId = createFundHolding(fundsWalletId, fundTypeId, "Fundo Multimercado", "4000.00", "4000.00")

        withdrawFromFund(holdingId, """{"resultDate":"2026-09-19","amount":1000.00,"fees":5,"taxes":10}""")
            .expectStatus().isCreated()

        assertEquals(1, restTestClient.contributionsOf(fundsWalletId, holdingId).size)

        val withdrawal = restTestClient.exitsOf(fundsWalletId, "fund", holdingId).single()

        assertAmount("1000", withdrawal.grossAmount)
        assertAmount("985", withdrawal.netAmount)
    }

    @Test
    fun `deleting a holding's most recent withdrawal reverses its quantity and cost basis`() {

        val holdingId = createStockHolding("RENT3", "50", "20.00", "22.00")

        withdrawFromStock(
            holdingId,
            """{"resultDate":"2026-09-19","quantity":20,"unitPrice":22.00}""",
        ).expectStatus().isCreated()

        val resultId = latestResult().externalId!!
        val resultsBefore = countResults()

        deleteStockWithdrawal(holdingId, resultId).expectStatus().isNoContent()

        assertEquals(resultsBefore - 1, countResults())

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$stocksWalletId&search=RENT3")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.content[0].quantity").isEqualTo(50)
            .jsonPath("$.content[0].costBasis").isEqualTo(1000.0)
    }

    @Test
    fun `deleting the withdrawal that fully closed a position reactivates the holding`() {

        val holdingId = createStockHolding("CPLE6", "15", "10.00", "11.00")

        withdrawFromStock(
            holdingId,
            """{"resultDate":"2026-09-19","quantity":15,"unitPrice":11.00}""",
        ).expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$stocksWalletId&search=CPLE6")
            .exchange()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(0)

        val resultId = latestResult().externalId!!

        deleteStockWithdrawal(holdingId, resultId).expectStatus().isNoContent()

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$stocksWalletId&search=CPLE6")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].quantity").isEqualTo(15)
    }

    @Test
    fun `deleting a fund withdrawal restores the withdrawn amount to the current value`() {

        val holdingId = createFundHolding(fundsWalletId, fundTypeId, "Fundo Cambial", "3000.00", "3000.00")

        withdrawFromFund(holdingId, """{"resultDate":"2026-09-19","amount":800.00}""")
            .expectStatus().isCreated()

        val resultId = latestResult().externalId!!

        deleteFundWithdrawal(holdingId, resultId).expectStatus().isNoContent()

        restTestClient.get()
            .uri("/private/v1/wallets/$fundsWalletId/fund-holdings/$holdingId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.currentValue").isEqualTo(3000.0)
    }

    @Test
    fun `deleting any withdrawal other than the most recent is rejected and deletes nothing`() {

        val holdingId = createStockHolding("EGIE3", "30", "40.00", "42.00")

        withdrawFromStock(
            holdingId,
            """{"resultDate":"2026-09-10","quantity":10,"unitPrice":42.00}""",
        ).expectStatus().isCreated()
        val firstResultId = latestResult().externalId!!

        withdrawFromStock(
            holdingId,
            """{"resultDate":"2026-09-19","quantity":10,"unitPrice":42.00}""",
        ).expectStatus().isCreated()

        val resultsBefore = countResults()

        deleteStockWithdrawal(holdingId, firstResultId).expectStatus().isEqualTo(409)

        assertEquals(resultsBefore, countResults())
    }

    @Test
    fun `deleting a withdrawal that doesn't belong to the holding responds 404`() {

        val holdingId = createStockHolding("SBSP3", "5", "60.00", "65.00")

        deleteStockWithdrawal(holdingId, UUID.randomUUID()).expectStatus().isNotFound()
    }

    @Test
    fun `a partial crypto withdrawal is listed with the holding in both its detail and its list`() {

        val cryptoWalletId = createWallet("Crypto Wallet 18", "crypto")
        val holdingId = createCryptoHolding(cryptoWalletId, "BTC", "2", "100.00")

        withdrawFromCrypto(
            cryptoWalletId,
            holdingId,
            """{"resultDate":"2026-09-19","quantity":0.5,"unitPrice":150.00,"fees":1,"taxes":2}""",
        ).expectStatus().isCreated()

        val withdrawal = restTestClient.exitsOf(cryptoWalletId, "crypto", holdingId).single()

        assertEquals(HoldingLedgerEntryType.WITHDRAWAL, withdrawal.type)
        assertAmount("0.5", withdrawal.quantity)
        assertAmount("75", withdrawal.grossAmount)
        assertAmount("72", withdrawal.netAmount)
        assertAmount("22", withdrawal.profit)

        restTestClient.get()
            .uri("/private/v1/wallets/$cryptoWalletId/crypto-holdings/$holdingId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.movementCount").isEqualTo(2)
            .jsonPath("$.realizedProfit").isEqualTo(22.0)
    }

    @Test
    fun `withdrawing a whole crypto position completes it and deleting that withdrawal reactivates it`() {

        val cryptoWalletId = createWallet("Crypto Wallet 19", "crypto")
        val holdingId = createCryptoHolding(cryptoWalletId, "ETH", "4", "50.00")

        withdrawFromCrypto(
            cryptoWalletId,
            holdingId,
            """{"resultDate":"2026-09-19","quantity":4,"unitPrice":60.00}""",
        ).expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$cryptoWalletId")
            .exchange()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(0)

        withdrawFromCrypto(
            cryptoWalletId,
            holdingId,
            """{"resultDate":"2026-09-19","quantity":1,"unitPrice":60.00}""",
        ).expectStatus().isBadRequest()
            .expectDetail("Este investimento já foi totalmente resgatado")

        val resultId = latestResult().externalId!!

        deleteCryptoWithdrawal(cryptoWalletId, holdingId, resultId).expectStatus().isNoContent()

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$cryptoWalletId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].quantity").isEqualTo(4)
    }

    @Test
    fun `a stock holding counts its withdrawal and sums its profit`() {

        val listedWalletId = createWallet("Stocks Wallet 20", "stocks")
        val holdingId = restTestClient.post()
            .uri("/private/v1/wallets/$listedWalletId/stock-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"$stockTypeId",
                  "ticker":"LREN3",
                  "name":"Holding LREN3",
                  "currentPrice":20.00,
                  "lot":{"lotDate":"2024-01-15","quantity":10,"price":10.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()
            .returnResult<StockHoldingResponse>()
            .responseBody!!
            .id

        restTestClient.post()
            .uri("/private/v1/wallets/$listedWalletId/stock-holdings/$holdingId/withdrawals")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"resultDate":"2026-09-19","quantity":4,"unitPrice":20.00,"fees":1,"taxes":2}""")
            .exchange()
            .expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/wallets/$listedWalletId/stock-holdings/$holdingId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.movementCount").isEqualTo(2)
            .jsonPath("$.realizedProfit").isEqualTo(37.0)
    }

    @Test
    fun `a fund holding counts its withdrawal and sums its profit`() {

        val listedWalletId = createWallet("Funds Wallet 21", "funds")
        val holdingId = restTestClient.post()
            .uri("/private/v1/wallets/$listedWalletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"$fundTypeId",
                  "name":"Fundo Listado",
                  "currentValue":2000.00,
                  "contribution":{"contributionDate":"2024-01-10","amount":1000.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()
            .returnResult<FundHoldingResponse>()
            .responseBody!!
            .id

        restTestClient.post()
            .uri("/private/v1/wallets/$listedWalletId/fund-holdings/$holdingId/withdrawals")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"resultDate":"2026-09-19","amount":500.00,"fees":5,"taxes":10}""")
            .exchange()
            .expectStatus().isCreated()

        restTestClient.get()
            .uri("/private/v1/wallets/$listedWalletId/fund-holdings/$holdingId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.movementCount").isEqualTo(2)
            .jsonPath("$.realizedProfit").isEqualTo(235.0)
    }

    @Test
    fun `withdrawing a whole fund completes it and deleting that withdrawal reactivates it`() {

        val holdingId = createFundHolding(fundsWalletId, fundTypeId, "Fundo Resgate Total", "1000.00", "1500.00")

        withdrawFromFund(holdingId, """{"resultDate":"2026-09-19","amount":1500.00}""")
            .expectStatus().isCreated()

        withdrawFromFund(holdingId, """{"resultDate":"2026-09-19","amount":1.00}""")
            .expectStatus().isBadRequest()
            .expectDetail("Este investimento já foi totalmente resgatado")

        deleteFundWithdrawal(holdingId, latestResult().externalId!!).expectStatus().isNoContent()

        restTestClient.get()
            .uri("/private/v1/wallets/$fundsWalletId/fund-holdings/$holdingId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.currentValue").isEqualTo(1500.0)

        withdrawFromFund(holdingId, """{"resultDate":"2026-09-20","amount":100.00}""")
            .expectStatus().isCreated()
    }

    @Test
    fun `withdrawing from or deleting a withdrawal of an unknown holding responds 404`() {

        val unknownHoldingId = UUID.randomUUID()

        withdrawFromStock(
            unknownHoldingId,
            """{"resultDate":"2026-09-19","quantity":1,"unitPrice":10.00}""",
        ).expectStatus().isNotFound()

        deleteStockWithdrawal(unknownHoldingId, UUID.randomUUID()).expectStatus().isNotFound()
    }

    @Test
    fun `a sale whose charges the cash cannot cover is refused for stocks, crypto and funds`() {
        val cryptoWalletId = createWallet("Crypto Wallet", "crypto")
        val cryptoId = createCryptoHolding(cryptoWalletId, "BTC", "10", "10.00")
        val fundId = createFundHolding(fundsWalletId, fundTypeId, "Fundo Sem Caixa", "1000.00", "1000.00")

        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-01","quantity":1,"unitPrice":10,"fees":50}""")
            .expectStatus().isEqualTo(409)
            .expectDetail(CHARGES_NOT_COVERED)
        withdrawFromCrypto(cryptoWalletId, cryptoId, """{"resultDate":"2024-03-01","quantity":1,"unitPrice":10,"taxes":50}""")
            .expectStatus().isEqualTo(409)
            .expectDetail(CHARGES_NOT_COVERED)
        withdrawFromFund(fundId, """{"resultDate":"2024-03-01","amount":10,"fees":30,"taxes":20}""")
            .expectStatus().isEqualTo(409)
            .expectDetail(CHARGES_NOT_COVERED)

        assertEquals(0, countResults())
        assertAmount("100", quantityOf(stocksWalletId, "PETR4"))
        assertAmount("10", quantityOf(cryptoWalletId, "BTC"))
        restTestClient.get()
            .uri("/private/v1/wallets/$fundsWalletId/fund-holdings/$fundId")
            .exchange()
            .expectBody()
            .jsonPath("$.currentValue").isEqualTo(1000.0)
        listOf(stocksWalletId, cryptoWalletId, fundsWalletId).forEach { walletId -> assertAmount("0", cashOf(walletId)) }
    }

    @Test
    fun `a sale with a negative net amount is saved when the wallet's cash covers it`() {
        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-01","quantity":10,"unitPrice":10}""")
            .expectStatus().isCreated()

        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-02","quantity":1,"unitPrice":10,"fees":50}""")
            .expectStatus().isCreated()

        assertEquals(2, countResults())
        assertAmount("60", cashOf(stocksWalletId))
    }

    @Test
    fun `a backdated sale that would leave a later bank withdrawal without cash is refused`() {
        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-01","quantity":8,"unitPrice":10}""")
            .expectStatus().isCreated()
        exchange(
            HttpMethod.POST,
            "/private/v1/wallets/$stocksWalletId/cash-withdrawals",
            """{"withdrawalDate":"2024-03-10","amount":80}""",
        ).expectStatus().isCreated()

        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-05","quantity":1,"unitPrice":10,"fees":50}""")
            .expectStatus().isEqualTo(409)
            .expectDetail(CHARGES_NOT_COVERED)

        assertEquals(1, countResults())
        assertAmount("92", quantityOf(stocksWalletId, "PETR4"))
    }

    @Test
    fun `a backdated sale that would leave a later transfer without cash is refused`() {
        val destinationId = createWallet("Destination Wallet", "stocks")
        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-01","quantity":8,"unitPrice":10}""")
            .expectStatus().isCreated()
        exchange(
            HttpMethod.POST,
            "/private/v1/wallets/$stocksWalletId/cash-transfers",
            """{"destinationWalletId":"$destinationId","transferDate":"2024-03-10","amount":80}""",
        ).expectStatus().isCreated()

        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-05","quantity":1,"unitPrice":10,"fees":50}""")
            .expectStatus().isEqualTo(409)
            .expectDetail(CHARGES_NOT_COVERED)

        assertEquals(1, countResults())
        assertAmount("80", cashOf(destinationId))
    }

    @Test
    fun `a wallet already short accepts a sale with a positive net amount but not another charge`() {
        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-01","quantity":1,"unitPrice":10}""")
            .expectStatus().isCreated()
        dsl.update(RESULTS).set(RESULTS.FEES, BigDecimal("50")).execute()
        assertAmount("-40", cashOf(stocksWalletId))

        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-02","quantity":1,"unitPrice":10}""")
            .expectStatus().isCreated()
        withdrawFromStock(petrobrasHoldingId, """{"resultDate":"2024-03-03","quantity":1,"unitPrice":10,"fees":11}""")
            .expectStatus().isEqualTo(409)
            .expectDetail(CHARGES_NOT_COVERED)

        assertEquals(2, countResults())
        assertAmount("-30", cashOf(stocksWalletId))
    }

    @Test
    fun `a holding of another kind is not found through the wrong kind's withdrawal routes`() {

        val stockHoldingId = createStockHolding("CMIG4", "10", "10.00", "11.00")
        val cryptoWalletId = createWallet("Crypto Wallet 24", "crypto")

        withdrawFromCrypto(
            stocksWalletId,
            stockHoldingId,
            """{"resultDate":"2026-09-19","quantity":1,"unitPrice":10.00}""",
        ).expectStatus().isNotFound()

        withdrawFromStock(
            stockHoldingId,
            """{"resultDate":"2026-09-19","quantity":1,"unitPrice":10.00}""",
        ).expectStatus().isCreated()
        val resultId = latestResult().externalId!!

        deleteCryptoWithdrawal(stocksWalletId, stockHoldingId, resultId).expectStatus().isNotFound()
        deleteFundWithdrawal(stockHoldingId, resultId).expectStatus().isNotFound()
        withdrawFromCrypto(cryptoWalletId, stockHoldingId, """{"resultDate":"2026-09-19","quantity":1,"unitPrice":10.00}""")
            .expectStatus().isNotFound()
    }

    private fun quantityOf(walletId: UUID, ticker: String): BigDecimal {
        val page = restTestClient.get()
            .uri("/private/v1/holdings?walletId=$walletId&search=$ticker")
            .exchange()
            .returnResult<Map<String, Any?>>()
            .responseBody!!
        val holding = (page["content"] as List<*>).single() as Map<*, *>

        return BigDecimal(holding["quantity"].toString())
    }

    companion object {
        private const val CHARGES_NOT_COVERED =
            "As taxas e os impostos deste resgate são maiores que o valor recebido, e o caixa da carteira não cobre a diferença."
    }
}
