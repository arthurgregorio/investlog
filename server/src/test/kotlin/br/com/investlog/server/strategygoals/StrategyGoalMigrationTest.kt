package br.com.investlog.server.strategygoals

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.migrate
import br.com.investlog.server.rollbackFrom
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals

class StrategyGoalMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var dsl: DSLContext

    @Test
    fun `rolls back the goals table with its type and applies them again`() {
        try {
            dataSource.rollbackFrom("26-1620-create-strategy-goals.xml")

            assertEquals(false, exists("to_regclass('finances.strategy_goals')"))
            assertEquals(false, exists("to_regtype('finances.goal_type')"))
        } finally {
            dataSource.migrate()
        }

        assertEquals(true, exists("to_regclass('finances.strategy_goals')"))
        assertEquals(true, exists("to_regtype('finances.goal_type')"))
    }

    private fun exists(lookup: String): Boolean =
        dsl.fetchSingle("SELECT $lookup IS NOT NULL").get(0, Boolean::class.java)
}
