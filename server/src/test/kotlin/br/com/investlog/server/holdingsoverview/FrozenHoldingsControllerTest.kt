package br.com.investlog.server.holdingsoverview

import br.com.investlog.server.createHoldingType
import br.com.investlog.server.createWallet
import br.com.investlog.server.exchange
import br.com.investlog.server.freeze
import br.com.investlog.server.holdingdetails.updateDetails
import br.com.investlog.server.holdingledger.lotsOf
import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.postCryptoHolding
import br.com.investlog.server.postFundHolding
import br.com.investlog.server.postStockHolding
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Order
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.test.web.servlet.client.RestTestClient
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertFalse

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FrozenHoldingsControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    lateinit var stocksWalletId: UUID
    lateinit var cryptoWalletId: UUID
    lateinit var fundsWalletId: UUID
    lateinit var stockTypeId: UUID
    lateinit var fundTypeId: UUID
    lateinit var hideFrozenStocksWalletId: UUID
    lateinit var hideFrozenCryptoWalletId: UUID
    lateinit var hideFrozenFundsWalletId: UUID

    @BeforeAll
    fun setup() {
        stocksWalletId = createWallet("Frozen Stocks Wallet", "stocks")
        cryptoWalletId = createWallet("Frozen Crypto Wallet", "crypto")
        fundsWalletId = createWallet("Frozen Funds Wallet", "funds")
        stockTypeId = createHoldingType("Ação Congelada", "STOCKS")
        fundTypeId = createHoldingType("Fundo Congelado", "FUNDS")
    }

    private fun createStockHolding(ticker: String, walletId: UUID = stocksWalletId): StockHoldingResponse =
        postStockHolding(walletId, stockTypeId, ticker, "2024-01-15", "10", "8.00", "10.00", "Holding $ticker")

    private fun createCryptoHolding(ticker: String, walletId: UUID = cryptoWalletId): CryptoHoldingResponse =
        postCryptoHolding(walletId, ticker, "2024-01-15", "2", "80.00", "100.00", "Holding $ticker")

    private fun createFundHolding(name: String, walletId: UUID = fundsWalletId): FundHoldingResponse =
        postFundHolding(walletId, fundTypeId, name, "2024-01-10", "1000.00", "1100.00")

    private fun patch(uri: String, body: String) = exchange(HttpMethod.PATCH, uri, body)

    private fun postLot(holdingId: UUID, kind: String) = exchange(
        HttpMethod.POST,
        "/private/v1/wallets/${if (kind == "stock") stocksWalletId else cryptoWalletId}/$kind-holdings/$holdingId/lots",
        """{"lotDate":"2024-03-10","quantity":5,"price":9.00}""",
    )

    private fun postContribution(holdingId: UUID) = exchange(
        HttpMethod.POST,
        "/private/v1/wallets/$fundsWalletId/fund-holdings/$holdingId/contributions",
        """{"contributionDate":"2024-03-10","amount":250.00}""",
    )

    @Test
    @Order(1)
    fun `every kind of holding is created unfrozen`() {

        assertFalse(createStockHolding("FRZS1").frozen)
        assertFalse(createCryptoHolding("FRZC1").frozen)
        assertFalse(createFundHolding("Fundo Frz 1").frozen)
    }

    @Test
    @Order(2)
    fun `patching a stock holding flips the flag and leaves every other field untouched`() {

        val holding = createStockHolding("FRZS2")

        patch("/private/v1/wallets/$stocksWalletId/stock-holdings/${holding.id}", """{"frozen":true}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.frozen").isEqualTo(true)
            .jsonPath("$.ticker").isEqualTo("FRZS2")
            .jsonPath("$.name").isEqualTo("Holding FRZS2")
            .jsonPath("$.currentPrice").isEqualTo(10.0)
            .jsonPath("$.movementCount").isEqualTo(1)

        patch("/private/v1/wallets/$stocksWalletId/stock-holdings/${holding.id}", """{"currentPrice":11.00}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.frozen").isEqualTo(true)
            .jsonPath("$.currentPrice").isEqualTo(11.0)

        patch("/private/v1/wallets/$stocksWalletId/stock-holdings/${holding.id}", """{"frozen":false}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.frozen").isEqualTo(false)
            .jsonPath("$.currentPrice").isEqualTo(11.0)
    }

    @Test
    @Order(3)
    fun `patching a crypto holding flips the flag and leaves every other field untouched`() {

        val holding = createCryptoHolding("FRZC2")

        patch("/private/v1/wallets/$cryptoWalletId/crypto-holdings/${holding.id}", """{"frozen":true}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.frozen").isEqualTo(true)
            .jsonPath("$.ticker").isEqualTo("FRZC2")
            .jsonPath("$.name").isEqualTo("Holding FRZC2")
            .jsonPath("$.currentPrice").isEqualTo(100.0)
            .jsonPath("$.movementCount").isEqualTo(1)

        restTestClient.updateDetails(cryptoWalletId, "crypto", holding.id, "name" to "Renamed")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.frozen").isEqualTo(true)
            .jsonPath("$.name").isEqualTo("Renamed")
    }

    @Test
    @Order(4)
    fun `patching a fund holding flips the flag and leaves every other field untouched`() {

        val holding = createFundHolding("Fundo Frz 2")

        patch("/private/v1/wallets/$fundsWalletId/fund-holdings/${holding.id}", """{"frozen":true}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.frozen").isEqualTo(true)
            .jsonPath("$.name").isEqualTo("Fundo Frz 2")
            .jsonPath("$.currentValue").isEqualTo(1100.0)
            .jsonPath("$.movementCount").isEqualTo(1)

        patch("/private/v1/wallets/$fundsWalletId/fund-holdings/${holding.id}", """{"currentValue":1200.00}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.frozen").isEqualTo(true)
            .jsonPath("$.currentValue").isEqualTo(1200.0)
    }

    @Test
    @Order(5)
    fun `a lot posted to a frozen stock holding returns 409 and persists nothing`() {

        val holding = createStockHolding("FRZS3")
        patch("/private/v1/wallets/$stocksWalletId/stock-holdings/${holding.id}", """{"frozen":true}""")
            .expectStatus().isOk()

        postLot(holding.id, "stock").expectStatus().isEqualTo(409)

        restTestClient.get()
            .uri("/private/v1/wallets/$stocksWalletId/stock-holdings")
            .exchange()
            .expectBody()
            .jsonPath("$.content[?(@.ticker == 'FRZS3')].movementCount").isEqualTo(1)
    }

    @Test
    @Order(6)
    fun `a lot posted to a frozen crypto holding returns 409 and persists nothing`() {

        val holding = createCryptoHolding("FRZC3")
        patch("/private/v1/wallets/$cryptoWalletId/crypto-holdings/${holding.id}", """{"frozen":true}""")
            .expectStatus().isOk()

        postLot(holding.id, "crypto").expectStatus().isEqualTo(409)

        restTestClient.get()
            .uri("/private/v1/wallets/$cryptoWalletId/crypto-holdings")
            .exchange()
            .expectBody()
            .jsonPath("$.content[?(@.ticker == 'FRZC3')].movementCount").isEqualTo(1)
    }

    @Test
    @Order(7)
    fun `a contribution posted to a frozen fund holding returns 409 and persists nothing`() {

        val holding = createFundHolding("Fundo Frz 3")
        patch("/private/v1/wallets/$fundsWalletId/fund-holdings/${holding.id}", """{"frozen":true}""")
            .expectStatus().isOk()

        postContribution(holding.id).expectStatus().isEqualTo(409)

        restTestClient.get()
            .uri("/private/v1/wallets/$fundsWalletId/fund-holdings")
            .exchange()
            .expectBody()
            .jsonPath("$.content[?(@.name == 'Fundo Frz 3')].movementCount").isEqualTo(1)
    }

    @Test
    @Order(8)
    fun `the 409 carries the standard problem payload`() {

        val holding = createStockHolding("FRZS4")
        patch("/private/v1/wallets/$stocksWalletId/stock-holdings/${holding.id}", """{"frozen":true}""")
            .expectStatus().isOk()

        postLot(holding.id, "stock")
            .expectStatus().isEqualTo(409)
            .expectBody()
            .jsonPath("$.status").isEqualTo(409)
            .jsonPath("$.detail").isNotEmpty()
            .jsonPath("$.timestamp").isNotEmpty()
    }

    @Test
    @Order(9)
    fun `an unfrozen holding still accepts a new position`() {

        val stock = createStockHolding("FRZS5")
        val crypto = createCryptoHolding("FRZC5")
        val fund = createFundHolding("Fundo Frz 5")

        postLot(stock.id, "stock").expectStatus().isCreated()
        postLot(crypto.id, "crypto").expectStatus().isCreated()
        postContribution(fund.id).expectStatus().isCreated()
    }

    @Test
    @Order(10)
    fun `unfreezing a holding lets it accept a new position again`() {

        val holding = createStockHolding("FRZS6")
        val uri = "/private/v1/wallets/$stocksWalletId/stock-holdings/${holding.id}"

        patch(uri, """{"frozen":true}""").expectStatus().isOk()
        postLot(holding.id, "stock").expectStatus().isEqualTo(409)

        patch(uri, """{"frozen":false}""").expectStatus().isOk()
        postLot(holding.id, "stock").expectStatus().isCreated()
    }

    @Test
    @Order(11)
    fun `everything except a new position stays allowed on a frozen holding`() {

        val holding = createStockHolding("FRZS7")
        val uri = "/private/v1/wallets/$stocksWalletId/stock-holdings/${holding.id}"
        patch(uri, """{"frozen":true}""").expectStatus().isOk()

        restTestClient.updateDetails(stocksWalletId, "stock", holding.id, "name" to "Edited").expectStatus().isOk()
        patch(uri, """{"currentPrice":12.00}""").expectStatus().isOk()

        restTestClient.delete()
            .uri("$uri/lots/${restTestClient.lotsOf(stocksWalletId, "stock", holding.id).single().id}")
            .exchange()
            .expectStatus().isNoContent()

        restTestClient.delete().uri(uri).exchange().expectStatus().isNoContent()
    }

    @Test
    @Order(12)
    fun `holdings overview returns the frozen flag on every row`() {

        val frozenStock = createStockHolding("FRZS8")
        createStockHolding("FRZS9")
        val frozenCrypto = createCryptoHolding("FRZC8")
        val frozenFund = createFundHolding("Fundo Frz 8")
        patch("/private/v1/wallets/$stocksWalletId/stock-holdings/${frozenStock.id}", """{"frozen":true}""")
            .expectStatus().isOk()
        patch("/private/v1/wallets/$cryptoWalletId/crypto-holdings/${frozenCrypto.id}", """{"frozen":true}""")
            .expectStatus().isOk()
        patch("/private/v1/wallets/$fundsWalletId/fund-holdings/${frozenFund.id}", """{"frozen":true}""")
            .expectStatus().isOk()

        restTestClient.get()
            .uri("/private/v1/holdings?size=100")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.content[?(@.ticker == 'FRZS8')].frozen").isEqualTo(true)
            .jsonPath("$.content[?(@.ticker == 'FRZS9')].frozen").isEqualTo(false)
            .jsonPath("$.content[?(@.ticker == 'FRZC8')].frozen").isEqualTo(true)
            .jsonPath("$.content[?(@.name == 'Fundo Frz 8')].frozen").isEqualTo(true)
    }

    @Test
    @Order(13)
    fun `holdings report returns the frozen flag on every row`() {

        restTestClient.get()
            .uri("/private/v1/holdings/report")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$[?(@.ticker == 'FRZS8')].frozen").isEqualTo(true)
            .jsonPath("$[?(@.ticker == 'FRZS9')].frozen").isEqualTo(false)
            .jsonPath("$[?(@.ticker == 'FRZC8')].frozen").isEqualTo(true)
            .jsonPath("$[?(@.name == 'Fundo Frz 8')].frozen").isEqualTo(true)
    }

    @Test
    @Order(14)
    fun `a report row merging a frozen holding with an unfrozen one reads as frozen`() {

        createCryptoHolding("FRZMRG")
        val frozen = createCryptoHolding("FRZMRG")
        val frozenUri = "/private/v1/wallets/$cryptoWalletId/crypto-holdings/${frozen.id}"
        patch(frozenUri, """{"frozen":true}""").expectStatus().isOk()

        restTestClient.get()
            .uri("/private/v1/holdings/report?walletId=$cryptoWalletId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$[?(@.ticker == 'FRZMRG')].quantity").isEqualTo(4)
            .jsonPath("$[?(@.ticker == 'FRZMRG')].frozen").isEqualTo(true)

        patch(frozenUri, """{"frozen":false}""").expectStatus().isOk()

        restTestClient.get()
            .uri("/private/v1/holdings/report?walletId=$cryptoWalletId")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$[?(@.ticker == 'FRZMRG')].frozen").isEqualTo(false)
    }

    private fun freezeHolding(walletId: UUID, holdingsPath: String, holdingId: UUID) =
        freeze("/private/v1/wallets/$walletId/$holdingsPath/$holdingId")

    private fun getHoldings(uri: String) = restTestClient.get()
        .uri(uri)
        .exchange()
        .expectStatus().isOk()
        .expectBody()

    @Test
    @Order(15)
    fun `hideFrozen drops frozen stocks, crypto and funds from the list and its total`() {

        hideFrozenStocksWalletId = createWallet("Hide Frozen Stocks Wallet", "stocks")
        hideFrozenCryptoWalletId = createWallet("Hide Frozen Crypto Wallet", "crypto")
        hideFrozenFundsWalletId = createWallet("Hide Frozen Funds Wallet", "funds")

        createStockHolding("HFZS1", hideFrozenStocksWalletId)
        freezeHolding(hideFrozenStocksWalletId, "stock-holdings", createStockHolding("HFZS2", hideFrozenStocksWalletId).id)
        createCryptoHolding("HFZC1", hideFrozenCryptoWalletId)
        freezeHolding(hideFrozenCryptoWalletId, "crypto-holdings", createCryptoHolding("HFZC2", hideFrozenCryptoWalletId).id)
        createFundHolding("Fundo Hfz 1", hideFrozenFundsWalletId)
        freezeHolding(hideFrozenFundsWalletId, "fund-holdings", createFundHolding("Fundo Hfz 2", hideFrozenFundsWalletId).id)

        for (walletId in listOf(hideFrozenStocksWalletId, hideFrozenCryptoWalletId, hideFrozenFundsWalletId)) {
            getHoldings("/private/v1/holdings?walletId=$walletId")
                .jsonPath("$.page.totalElements").isEqualTo(2)
                .jsonPath("$.content[?(@.frozen == true)]").isNotEmpty()

            getHoldings("/private/v1/holdings?walletId=$walletId&hideFrozen=false")
                .jsonPath("$.page.totalElements").isEqualTo(2)

            getHoldings("/private/v1/holdings?walletId=$walletId&hideFrozen=true")
                .jsonPath("$.page.totalElements").isEqualTo(1)
                .jsonPath("$.content.length()").isEqualTo(1)
                .jsonPath("$.content[?(@.frozen == true)]").isEmpty()
        }
    }

    @Test
    @Order(16)
    fun `hideFrozen combines with the kind, wallet and search filters`() {

        getHoldings("/private/v1/holdings?kind=STOCKS&search=hfzs")
            .jsonPath("$.page.totalElements").isEqualTo(2)

        getHoldings("/private/v1/holdings?kind=STOCKS&search=hfzs&hideFrozen=true")
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].ticker").isEqualTo("HFZS1")

        getHoldings("/private/v1/holdings?kind=CRYPTO&walletId=$hideFrozenCryptoWalletId&hideFrozen=true")
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].ticker").isEqualTo("HFZC1")

        getHoldings("/private/v1/holdings?kind=FUNDS&search=hfz&hideFrozen=true")
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].name").isEqualTo("Fundo Hfz 1")
    }

    @Test
    @Order(17)
    fun `the holdings report honors hideFrozen`() {

        for (walletId in listOf(hideFrozenStocksWalletId, hideFrozenCryptoWalletId, hideFrozenFundsWalletId)) {
            getHoldings("/private/v1/holdings/report?walletId=$walletId")
                .jsonPath("$.length()").isEqualTo(2)

            getHoldings("/private/v1/holdings/report?walletId=$walletId&hideFrozen=true")
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[?(@.frozen == true)]").isEmpty()
        }

        getHoldings("/private/v1/holdings/report?kind=STOCKS&search=hfzs&hideFrozen=true")
            .jsonPath("$.length()").isEqualTo(1)
            .jsonPath("$[0].ticker").isEqualTo("HFZS1")
    }
}
