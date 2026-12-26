package br.com.investlog.server

import org.springframework.context.ConfigurableApplicationContext
import org.springframework.test.context.TestContext
import org.springframework.test.context.support.AbstractTestExecutionListener

class SharedStateResetTestExecutionListener : AbstractTestExecutionListener() {

    override fun beforeTestClass(testContext: TestContext) {
        val context = testContext.applicationContext as ConfigurableApplicationContext
        if (context.getBeanNamesForType(SharedPostgresConnectionDetails::class.java).isEmpty()) return

        SharedStateReset(context).reset()
    }
}
