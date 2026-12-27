package br.com.investlog.server

import org.jooq.ExecuteContext
import org.jooq.ExecuteListener
import org.jooq.ExecuteListenerProvider
import org.jooq.impl.DefaultExecuteListenerProvider
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import java.util.concurrent.CopyOnWriteArrayList

class StatementCounter : ExecuteListener {

    private val statements = CopyOnWriteArrayList<String>()

    override fun executeStart(ctx: ExecuteContext) {
        statements += ctx.sql() ?: ctx.batchSQL().joinToString("; ")
    }

    fun statementsDuring(action: () -> Unit): List<String> {
        val before = statements.size
        action()
        return statements.drop(before)
    }
}

@TestConfiguration
class StatementCountingConfiguration {

    @Bean
    fun statementCounter(): StatementCounter = StatementCounter()

    @Bean
    fun statementCounterListenerProvider(statementCounter: StatementCounter): ExecuteListenerProvider =
        DefaultExecuteListenerProvider(statementCounter)
}
