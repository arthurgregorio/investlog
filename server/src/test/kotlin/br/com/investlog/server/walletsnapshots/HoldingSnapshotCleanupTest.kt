package br.com.investlog.server.walletsnapshots

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_DAILY_SNAPSHOTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HoldingSnapshotCleanupTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    private lateinit var stockTypeId: UUID
    private lateinit var fundTypeId: UUID

    @BeforeAll
    fun setup() {
        stockTypeId = createHoldingType("Snapshot Stock Type", "STOCKS")
        fundTypeId = createHoldingType("Snapshot Fund Type", "FUNDS")
    }

    @Test
    fun `deleting a holding removes its snapshots and leaves those of another kind with the same id`() {
        val stockWalletId = createWallet("Snapshot Delete Stocks", "STOCKS")
        val cryptoWalletId = createWallet("Snapshot Delete Crypto", "CRYPTO")
        val fundWalletId = createWallet("Snapshot Delete Funds", "FUNDS")
        val stockId = createStock(stockWalletId, "SNDL3")
        val cryptoId = createCrypto(cryptoWalletId, "SNDL")
        val fundId = createFund(fundWalletId, "Snapshot Delete Fund")
        val stockInternalId = stockInternalId(stockId)
        recordSnapshot(WalletKind.STOCKS, stockInternalId, stockWalletId)
        recordSnapshot(WalletKind.CRYPTO, stockInternalId, cryptoWalletId)
        recordSnapshot(WalletKind.CRYPTO, cryptoInternalId(cryptoId), cryptoWalletId, daysAgo = 2)
        recordSnapshot(WalletKind.FUNDS, fundInternalId(fundId), fundWalletId)
        val cryptoInternalId = cryptoInternalId(cryptoId)
        val fundInternalId = fundInternalId(fundId)

        delete("/private/v1/wallets/$stockWalletId/stock-holdings/$stockId")

        assertEquals(0, snapshotWallets(WalletKind.STOCKS, stockInternalId).size)
        assertEquals(
            if (cryptoInternalId == stockInternalId) 2 else 1,
            snapshotWallets(WalletKind.CRYPTO, stockInternalId).size,
        )

        delete("/private/v1/wallets/$cryptoWalletId/crypto-holdings/$cryptoId")
        delete("/private/v1/wallets/$fundWalletId/fund-holdings/$fundId")

        assertEquals(0, snapshotWallets(WalletKind.CRYPTO, cryptoInternalId).size)
        assertEquals(0, snapshotWallets(WalletKind.FUNDS, fundInternalId).size)
    }

    @Test
    fun `a whole move takes the history along, so deleting the old wallet keeps it`() {
        val originId = createWallet("Snapshot Move Origin", "STOCKS")
        val destinationId = createWallet("Snapshot Move Destination", "STOCKS")
        val holdingId = createStock(originId, "SNMV3")
        val internalId = stockInternalId(holdingId)
        recordSnapshot(WalletKind.STOCKS, internalId, originId)

        move(originId, destinationId, holdingId)

        assertEquals(listOf(walletInternalId(destinationId)), snapshotWallets(WalletKind.STOCKS, internalId))

        delete("/private/v1/wallets/$originId")

        assertEquals(1, snapshotWallets(WalletKind.STOCKS, internalId).size)
    }

    @Test
    fun `a move that merges into an existing holding removes the history of the holding it deletes`() {
        val originId = createWallet("Snapshot Merge Origin", "STOCKS")
        val destinationId = createWallet("Snapshot Merge Destination", "STOCKS")
        val movedId = createStock(originId, "SNMG3")
        val targetId = createStock(destinationId, "SNMG3")
        val movedInternalId = stockInternalId(movedId)
        val targetInternalId = stockInternalId(targetId)
        recordSnapshot(WalletKind.STOCKS, movedInternalId, originId)
        recordSnapshot(WalletKind.STOCKS, targetInternalId, destinationId)

        move(originId, destinationId, movedId)

        assertEquals(0, snapshotWallets(WalletKind.STOCKS, movedInternalId).size)
        assertEquals(1, snapshotWallets(WalletKind.STOCKS, targetInternalId).size)
    }

    private fun createHoldingType(name: String, kind: String): UUID = restTestClient.post()
        .uri("/private/v1/holding-types")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kinds":["$kind"]}""")
        .exchange()
        .returnResult<TypeResponse>()
        .responseBody!!
        .id

    private fun createWallet(name: String, kind: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"name":"$name","kind":"$kind","currency":"BRL"}""")
        .exchange()
        .returnResult<WalletResponse>()
        .responseBody!!
        .id

    private fun createStock(walletId: UUID, ticker: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets/$walletId/stock-holdings")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"typeId":"$stockTypeId","ticker":"$ticker","lot":{"lotDate":"2025-01-10","quantity":10,"price":10}}""")
        .exchange()
        .expectStatus().isCreated()
        .returnResult<StockHoldingResponse>()
        .responseBody!!
        .id

    private fun createCrypto(walletId: UUID, ticker: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets/$walletId/crypto-holdings")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"ticker":"$ticker","name":"$ticker","lot":{"lotDate":"2025-01-10","quantity":1,"price":10}}""")
        .exchange()
        .expectStatus().isCreated()
        .returnResult<CryptoHoldingResponse>()
        .responseBody!!
        .id

    private fun createFund(walletId: UUID, name: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets/$walletId/fund-holdings")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"typeId":"$fundTypeId","name":"$name","currentValue":100,"contribution":{"contributionDate":"2025-01-10","amount":100}}""")
        .exchange()
        .expectStatus().isCreated()
        .returnResult<FundHoldingResponse>()
        .responseBody!!
        .id

    private fun move(originId: UUID, destinationId: UUID, holdingId: UUID) {
        restTestClient.post()
            .uri("/private/v1/wallets/$originId/moves")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"destinationWalletId":"$destinationId","items":[{"holdingId":"$holdingId"}]}""")
            .exchange()
            .expectStatus().is2xxSuccessful()
    }

    private fun delete(uri: String) {
        restTestClient.delete().uri(uri).exchange().expectStatus().isNoContent()
    }

    private fun walletInternalId(externalId: UUID): Long =
        dsl.select(WALLETS.ID).from(WALLETS).where(WALLETS.EXTERNAL_ID.eq(externalId)).fetchSingle().value1()!!

    private fun stockInternalId(externalId: UUID): Long =
        dsl.select(STOCK_HOLDINGS.ID).from(STOCK_HOLDINGS).where(STOCK_HOLDINGS.EXTERNAL_ID.eq(externalId)).fetchSingle().value1()!!

    private fun cryptoInternalId(externalId: UUID): Long =
        dsl.select(CRYPTO_HOLDINGS.ID).from(CRYPTO_HOLDINGS).where(CRYPTO_HOLDINGS.EXTERNAL_ID.eq(externalId)).fetchSingle().value1()!!

    private fun fundInternalId(externalId: UUID): Long =
        dsl.select(FUND_HOLDINGS.ID).from(FUND_HOLDINGS).where(FUND_HOLDINGS.EXTERNAL_ID.eq(externalId)).fetchSingle().value1()!!

    private fun recordSnapshot(kind: WalletKind, holdingId: Long, walletId: UUID, daysAgo: Long = 1) {
        dsl.insertInto(HOLDING_DAILY_SNAPSHOTS)
            .set(HOLDING_DAILY_SNAPSHOTS.KIND, kind)
            .set(HOLDING_DAILY_SNAPSHOTS.HOLDING_ID, holdingId)
            .set(HOLDING_DAILY_SNAPSHOTS.WALLET_ID, walletInternalId(walletId))
            .set(HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE, LocalDate.now().minusDays(daysAgo))
            .set(HOLDING_DAILY_SNAPSHOTS.COST_BASIS, BigDecimal.ZERO)
            .execute()
    }

    private fun snapshotWallets(kind: WalletKind, holdingId: Long): List<Long> =
        dsl.select(HOLDING_DAILY_SNAPSHOTS.WALLET_ID)
            .from(HOLDING_DAILY_SNAPSHOTS)
            .where(HOLDING_DAILY_SNAPSHOTS.KIND.eq(kind))
            .and(HOLDING_DAILY_SNAPSHOTS.HOLDING_ID.eq(holdingId))
            .fetch { record -> record.value1()!! }
}
