package br.com.investlog.server.fundholdings

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.FUND_HOLDINGS
import br.com.investlog.server.jooq.finances.tables.references.HOLDINGS_OVERVIEW
import br.com.investlog.server.jooq.finances.tables.references.HOLDING_DAILY_SNAPSHOTS
import br.com.investlog.server.migrate
import br.com.investlog.server.rollbackFrom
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
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FundValueDateMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var dataSource: DataSource

    private lateinit var changedFundId: UUID
    private lateinit var unchangedFundId: UUID
    private lateinit var neverSnapshottedFundId: UUID

    @BeforeAll
    fun setup() {
        val fundTypeId = post<TypeResponse>("/private/v1/holding-types", """{"name":"Migração","kinds":["FUNDS"]}""").id
        val walletId = post<WalletResponse>("/private/v1/wallets", """{"name":"Migração","kind":"FUNDS","currency":"BRL"}""").id

        fun createFund(name: String): UUID = post<FundHoldingResponse>(
            "/private/v1/wallets/$walletId/fund-holdings",
            """{"typeId":"$fundTypeId","name":"$name","currentValue":100,
               "contribution":{"contributionDate":"2024-01-10","amount":100}}""",
        ).id

        changedFundId = createFund("Mudou")
        unchangedFundId = createFund("Parado")
        neverSnapshottedFundId = createFund("Sem histórico")
        dsl.update(FUND_HOLDINGS).set(FUND_HOLDINGS.UPDATED_AT, OffsetDateTime.parse("2025-05-02T01:00:00Z")).execute()

        snapshot(changedFundId, "2025-01-01", "100")
        snapshot(changedFundId, "2025-01-02", "110")
        snapshot(changedFundId, "2025-01-03", "120")
        snapshot(changedFundId, "2025-01-04", "120")
        snapshot(unchangedFundId, "2025-01-01", "100")
        snapshot(unchangedFundId, "2025-01-02", "100")
    }

    @Test
    fun `the backfill takes the last day the value changed, or the day of the last write in Sao Paulo`() {
        dsl.execute(javaClass.classLoader.getResource(BACKFILL_SQL)!!.readText())

        assertEquals(
            mapOf(
                changedFundId to LocalDate.parse("2025-01-03"),
                unchangedFundId to LocalDate.parse("2025-05-01"),
                neverSnapshottedFundId to LocalDate.parse("2025-05-01"),
            ),
            valueDates(),
        )
    }

    @Test
    fun `the migration can be rolled back and applied again`() {
        dataSource.rollbackFrom(CHANGELOG)
        dataSource.migrate()

        assertEquals(3, dsl.fetchCount(HOLDINGS_OVERVIEW, HOLDINGS_OVERVIEW.KIND.eq(WalletKind.FUNDS)))
        assertEquals(3, valueDates().size)
    }

    private fun valueDates(): Map<UUID, LocalDate> =
        dsl.select(FUND_HOLDINGS.EXTERNAL_ID, FUND_HOLDINGS.CURRENT_VALUE_UPDATED_ON)
            .from(FUND_HOLDINGS)
            .fetch()
            .associate { record -> record.value1()!! to record.value2()!! }

    private fun snapshot(holdingExternalId: UUID, date: String, currentValue: String) {
        val holding = dsl.selectFrom(FUND_HOLDINGS).where(FUND_HOLDINGS.EXTERNAL_ID.eq(holdingExternalId)).fetchSingle()

        dsl.insertInto(HOLDING_DAILY_SNAPSHOTS)
            .set(HOLDING_DAILY_SNAPSHOTS.KIND, WalletKind.FUNDS)
            .set(HOLDING_DAILY_SNAPSHOTS.HOLDING_ID, holding.id)
            .set(HOLDING_DAILY_SNAPSHOTS.WALLET_ID, holding.walletId)
            .set(HOLDING_DAILY_SNAPSHOTS.SNAPSHOT_DATE, LocalDate.parse(date))
            .set(HOLDING_DAILY_SNAPSHOTS.CURRENT_VALUE, BigDecimal(currentValue))
            .set(HOLDING_DAILY_SNAPSHOTS.COST_BASIS, BigDecimal(currentValue))
            .execute()
    }

    private inline fun <reified T : Any> post(uri: String, body: String): T = restTestClient.post()
        .uri(uri)
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
        .expectStatus().isCreated()
        .returnResult<T>()
        .responseBody!!

    companion object {
        private const val CHANGELOG = "26-1900-add-fixed-income-fields-to-fund-holdings.xml"
        private const val BACKFILL_SQL = "db/changelog/changes/2026/12/26-1900-backfill-fund-value-updated-on.sql"
    }
}
