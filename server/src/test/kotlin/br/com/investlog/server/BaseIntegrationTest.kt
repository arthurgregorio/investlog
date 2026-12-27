package br.com.investlog.server

import br.com.investlog.server.BaseIntegrationTest.Companion.ACTIVE_PROFILE
import br.com.investlog.server.currencyrates.services.CurrencyRateService
import br.com.investlog.server.shared.security.UserRepository
import org.jooq.DSLContext
import org.junit.jupiter.api.MethodOrderer
import org.junit.jupiter.api.TestMethodOrder
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.client.RestTestClient

@AutoConfigureRestTestClient
@ActiveProfiles(ACTIVE_PROFILE)
@Import(value = [TestcontainersConfiguration::class, RestClientTestConfiguration::class])
@TestMethodOrder(MethodOrderer.OrderAnnotation::class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BaseIntegrationTest internal constructor() {

    @Autowired
    internal lateinit var apiClient: RestTestClient

    @Autowired
    internal lateinit var testDsl: DSLContext

    @Autowired
    internal lateinit var testUsers: UserRepository

    @Autowired
    internal lateinit var testCurrencyRates: CurrencyRateService

    companion object {
        const val ACTIVE_PROFILE = "test"
    }
}
