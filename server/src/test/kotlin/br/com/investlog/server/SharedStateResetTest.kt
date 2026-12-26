package br.com.investlog.server

import br.com.investlog.server.auth.security.GoogleLinkTokenStore
import br.com.investlog.server.auth.security.LoginAttemptLimiter
import br.com.investlog.server.config.core.CachingConfiguration.Companion.CRYPTO_TICKER_RESOLUTION_CACHE
import br.com.investlog.server.configurations.ConfigurationKey
import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.jooq.system.tables.references.CONFIGURATIONS
import br.com.investlog.server.shared.exceptions.TooManyLoginAttemptsException
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.cache.CacheManager
import org.springframework.context.ApplicationContext
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedStateResetTest : BaseIntegrationTest() {

    @Autowired
    lateinit var applicationContext: ApplicationContext

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var configurationService: ConfigurationService

    @Autowired
    lateinit var loginAttemptLimiter: LoginAttemptLimiter

    @Autowired
    lateinit var googleLinkTokenStore: GoogleLinkTokenStore

    @Autowired
    lateinit var cacheManager: CacheManager

    @Autowired
    lateinit var adminSessionCookieInterceptor: AdminSessionCookieInterceptor

    @Test
    fun `restores the rows and sequences left by the migrations and empties every other table`() {
        reset()
        val configurations = dsl.selectFrom(CONFIGURATIONS).orderBy(CONFIGURATIONS.KEY).fetchMaps()
        val walletSequence = walletSequencePosition()

        createWallet()
        dsl.deleteFrom(CONFIGURATIONS).execute()
        dsl.execute("CREATE TABLE finances.reset_probe (id BIGINT GENERATED ALWAYS AS IDENTITY)")
        try {
            dsl.execute("INSERT INTO finances.reset_probe DEFAULT VALUES")
            assertNotEquals(walletSequence, walletSequencePosition())

            reset()

            assertEquals(0, dsl.fetchCount(WALLETS))
            assertEquals(walletSequence, walletSequencePosition())
            assertEquals(configurations, dsl.selectFrom(CONFIGURATIONS).orderBy(CONFIGURATIONS.KEY).fetchMaps())
            assertEquals(0, dsl.fetchOne("SELECT count(*) FROM finances.reset_probe")!!.get(0, Int::class.java))
        } finally {
            dsl.execute("DROP TABLE finances.reset_probe")
        }
    }

    @Test
    fun `clears the state the application keeps in memory`() {
        createWallet()
        configurationService.update(ConfigurationKey.STOCK_PRICE_SYNC_ENABLED.key, "true")
        repeat(10) { loginAttemptLimiter.recordFailure(ATTEMPT_KEY) }
        assertFailsWith<TooManyLoginAttemptsException> { loginAttemptLimiter.checkNotLocked(ATTEMPT_KEY) }
        val linkToken = googleLinkTokenStore.issue("subject", "someone@example.com", "Someone", null)
        val cryptoTickers = cacheManager.getCache(CRYPTO_TICKER_RESOLUTION_CACHE)!!
        cryptoTickers.put("BTC", "bitcoin")
        assertNotNull(adminSessionCookieInterceptor.adminSessionCookie)

        reset()

        assertFalse(configurationService.isEnabled(ConfigurationKey.STOCK_PRICE_SYNC_ENABLED))
        loginAttemptLimiter.checkNotLocked(ATTEMPT_KEY)
        assertNull(googleLinkTokenStore.consume(linkToken))
        assertNull(cryptoTickers.get("BTC"))
        assertNull(adminSessionCookieInterceptor.adminSessionCookie)
        createWallet()
        assertTrue(dsl.fetchCount(WALLETS) == 1)
    }

    private fun reset() = SharedStateReset(applicationContext as ConfigurableApplicationContext).reset()

    private fun walletSequencePosition(): String {
        val sequence = dsl.fetchOne("SELECT pg_get_serial_sequence('finances.wallets', 'id')")!!.get(0, String::class.java)
        return dsl.fetchOne("SELECT last_value, is_called FROM $sequence")!!.intoList().joinToString()
    }

    private fun createWallet() {
        restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Reset","kind":"stocks","currency":"BRL"}""")
            .exchange()
            .expectStatus().isCreated()
    }

    companion object {
        private const val ATTEMPT_KEY = "someone@example.com|192.0.2.1"
    }
}
