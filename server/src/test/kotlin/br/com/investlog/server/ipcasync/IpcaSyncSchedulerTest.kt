package br.com.investlog.server.ipcasync

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.ipcasync.scheduler.IpcaSyncScheduler
import br.com.investlog.server.jooq.finances.tables.references.IPCA_INDEX
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock.aResponse
import com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.anyUrl
import com.github.tomakehurst.wiremock.client.WireMock.equalTo
import com.github.tomakehurst.wiremock.client.WireMock.get
import com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import com.github.tomakehurst.wiremock.client.WireMock.okJson
import com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo
import com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig
import org.jooq.DSLContext
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

@Import(IpcaSyncSchedulerTest.FixedClockConfiguration::class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IpcaSyncSchedulerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var ipcaSyncScheduler: IpcaSyncScheduler

    @Autowired
    lateinit var dsl: DSLContext

    @BeforeEach
    fun reset() {
        wireMockServer.resetAll()
        dsl.deleteFrom(IPCA_INDEX).execute()
        setSyncEnabled(true)
    }

    @AfterAll
    fun tearDown() {
        wireMockServer.stop()
    }

    @Test
    fun `the first run loads the series from sixty months back`() {
        stubSeries("""[{"data":"01/10/2026","valor":"0.14"},{"data":"01/11/2026","valor":"0.36"}]""")

        ipcaSyncScheduler.syncSeries()

        wireMockServer.verify(
            1,
            getRequestedFor(urlPathEqualTo(SERIES_PATH))
                .withQueryParam("formato", equalTo("json"))
                .withQueryParam("dataInicial", equalTo("01/12/2021"))
                .withQueryParam("dataFinal", equalTo("26/12/2026")),
        )
        assertStored("2026-10-01" to "0.14", "2026-11-01" to "0.36")
    }

    @Test
    fun `a later run asks only for the months after the latest stored one`() {
        store("2026-08-01" to "-0.32")
        stubSeries("""[{"data":"01/09/2026","valor":"0.82"}]""")

        ipcaSyncScheduler.syncSeries()

        wireMockServer.verify(
            1,
            getRequestedFor(urlPathEqualTo(SERIES_PATH)).withQueryParam("dataInicial", equalTo("01/09/2026")),
        )
        assertStored("2026-08-01" to "-0.32", "2026-09-01" to "0.82")
    }

    @Test
    fun `a month with deflation is stored with its sign`() {
        store("2026-07-01" to "0.07")
        stubSeries("""[{"data":"01/08/2026","valor":"-0.32"}]""")

        ipcaSyncScheduler.syncSeries()

        assertStored("2026-07-01" to "0.07", "2026-08-01" to "-0.32")
    }

    @Test
    fun `nothing is requested when the previous month is already stored`() {
        store("2026-11-01" to "0.36")

        ipcaSyncScheduler.syncSeries()

        wireMockServer.verify(0, anyRequestedFor(anyUrl()))
    }

    @Test
    fun `nothing is requested while the sync is off`() {
        setSyncEnabled(false)

        ipcaSyncScheduler.syncSeries()

        wireMockServer.verify(0, anyRequestedFor(anyUrl()))
        assertStored()
    }

    @Test
    fun `a window with no values answers 404 and changes nothing`() {
        store("2026-10-01" to "0.14")
        wireMockServer.stubFor(
            get(urlPathEqualTo(SERIES_PATH))
                .willReturn(aResponse().withStatus(404).withBody("""{"erro":{"statusCode":404}}"""))
        )

        ipcaSyncScheduler.syncSeries()

        assertStored("2026-10-01" to "0.14")
    }

    @Test
    fun `a server error leaves the table unchanged`() {
        store("2026-09-01" to "0.82")
        wireMockServer.stubFor(get(urlPathEqualTo(SERIES_PATH)).willReturn(aResponse().withStatus(500)))

        ipcaSyncScheduler.syncSeries()

        wireMockServer.verify(1, getRequestedFor(urlPathEqualTo(SERIES_PATH)))
        assertStored("2026-09-01" to "0.82")
    }

    private fun stubSeries(body: String) {
        wireMockServer.stubFor(get(urlPathEqualTo(SERIES_PATH)).willReturn(okJson(body)))
    }

    private fun setSyncEnabled(enabled: Boolean) {
        restTestClient.patch()
            .uri("/private/v1/configurations/ipca_sync_enabled")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"value":"$enabled"}""")
            .exchange()
            .expectStatus().isOk()
    }

    private fun store(vararg months: Pair<String, String>) {
        months.forEach { (month, variation) ->
            dsl.insertInto(IPCA_INDEX, IPCA_INDEX.REFERENCE_MONTH, IPCA_INDEX.VARIATION)
                .values(LocalDate.parse(month), BigDecimal(variation))
                .execute()
        }
    }

    private fun assertStored(vararg months: Pair<String, String>) {
        val stored = dsl.select(IPCA_INDEX.REFERENCE_MONTH, IPCA_INDEX.VARIATION)
            .from(IPCA_INDEX)
            .orderBy(IPCA_INDEX.REFERENCE_MONTH)
            .fetch { record -> record.value1().toString() to record.value2()!!.toPlainString() }

        assertEquals(months.toList(), stored)
    }

    @TestConfiguration(proxyBeanMethods = false)
    class FixedClockConfiguration {

        @Bean
        @Primary
        fun fixedClock(): Clock = Clock.fixed(Instant.parse("2026-12-26T15:00:00Z"), ZoneOffset.UTC)
    }

    companion object {
        private const val SERIES_PATH = "/dados/serie/bcdata.sgs.433/dados"
        private val wireMockServer = WireMockServer(wireMockConfig().dynamicPort())

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            wireMockServer.start()
            registry.add("investlog.bcb.base-url") { "http://localhost:${wireMockServer.port()}" }
        }
    }
}
