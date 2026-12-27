package br.com.investlog.server.strategygoals

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.migrate
import br.com.investlog.server.rollbackFrom
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals

class StrategySnapshotMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var dsl: DSLContext

    @Test
    fun `rolls back the history tables and applies them again`() {
        try {
            dataSource.rollbackFrom("26-1610-create-strategy-snapshots.xml")

            assertEquals(0, historyTableCount())
        } finally {
            dataSource.migrate()
        }

        assertEquals(2, historyTableCount())
    }

    private fun historyTableCount(): Int =
        dsl.fetchSingle(
            "SELECT COUNT(*) FROM information_schema.tables " +
                "WHERE table_schema = 'finances' AND table_name IN ('strategy_daily_snapshots', 'strategy_positions')"
        ).get(0, Int::class.java)
}
