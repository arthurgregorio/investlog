package br.com.investlog.server.ipcasync

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.system.tables.references.CONFIGURATIONS
import br.com.investlog.server.migrateChangelog
import br.com.investlog.server.rollbackFrom
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals

class IpcaMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var dsl: DSLContext

    @Test
    fun `rolls back the series table and its setting, and applies them again`() {
        dataSource.rollbackFrom("26-1600-create-ipca-index.xml")

        assertEquals(false, seriesTableExists())
        assertEquals(0, settingCount())

        dataSource.migrateChangelog()

        assertEquals(true, seriesTableExists())
        assertEquals(1, settingCount())
    }

    private fun seriesTableExists(): Boolean =
        dsl.fetchSingle("SELECT to_regclass('finances.ipca_index') IS NOT NULL").get(0, Boolean::class.java)

    private fun settingCount(): Int =
        dsl.fetchCount(CONFIGURATIONS, CONFIGURATIONS.KEY.eq("ipca_sync_enabled"))
}
