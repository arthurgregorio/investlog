package br.com.investlog.server

import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.context.ConfigurableApplicationContext

abstract class IsolatedIntegrationTest : BaseIntegrationTest() {

    @Autowired
    private lateinit var resettableContext: ApplicationContext

    @BeforeEach
    fun resetSharedState() {
        SharedStateReset(resettableContext as ConfigurableApplicationContext).reset()
    }
}
