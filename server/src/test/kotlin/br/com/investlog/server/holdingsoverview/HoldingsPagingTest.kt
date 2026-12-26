package br.com.investlog.server.holdingsoverview

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.stockholdings.rest.payloads.StockHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HoldingsPagingTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var jsonMapper: JsonMapper

    private val createdIds = mutableSetOf<String>()

    @BeforeAll
    fun setup() {
        val typeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Paging Type","kinds":["STOCKS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id
        val walletId = restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Paging Wallet","kind":"STOCKS","currency":"BRL"}""")
            .exchange()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id
        repeat(HOLDING_COUNT) { index -> createdIds.add(createHolding(walletId, typeId, "PAGE${index}").toString()) }
    }

    @Test
    fun `holdings with equal sort values each appear on exactly one page`() {
        listOf("", "&sort=wallet,asc", "&sort=invested,desc").forEach { sort ->
            val ids = (0 until PAGE_COUNT).flatMap { page -> pageIds("size=$PAGE_SIZE&page=$page$sort") }

            assertEquals(HOLDING_COUNT, ids.size, sort)
            assertEquals(createdIds, ids.toSet(), sort)
        }
    }

    private fun pageIds(query: String): List<String> {
        val body = restTestClient.get()
            .uri("/private/v1/holdings?$query")
            .exchange()
            .expectStatus().isOk()
            .returnResult<String>()
            .responseBody!!
        return jsonMapper.readTree(body).get("content").values().map { row -> row.get("id").asString() }
    }

    private fun createHolding(walletId: UUID, typeId: UUID, ticker: String): UUID = restTestClient.post()
        .uri("/private/v1/wallets/$walletId/stock-holdings")
        .contentType(MediaType.APPLICATION_JSON)
        .body("""{"typeId":"$typeId","ticker":"$ticker","lot":{"lotDate":"2025-01-10","quantity":10,"price":10}}""")
        .exchange()
        .expectStatus().isCreated()
        .returnResult<StockHoldingResponse>()
        .responseBody!!
        .id

    private companion object {
        const val HOLDING_COUNT = 24
        const val PAGE_SIZE = 5
        const val PAGE_COUNT = 5
    }
}
