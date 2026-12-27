package br.com.investlog.server.walletsnapshots

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.migrate
import br.com.investlog.server.rollbackFrom
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDate
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals

class SnapshotCleanupMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var dsl: DSLContext

    @Test
    fun `deletes only orphaned snapshots and moves the others under their holding's current wallet`() {
        dataSource.rollbackFrom(CHANGELOG)
        val owner = createUser("snapshot-owner@example.test")
        val other = createUser("snapshot-other@example.test")
        dsl.execute("INSERT INTO finances.holding_types (name, kinds) VALUES ('$TYPE_NAME', '{STOCKS,FUNDS}')")

        val kept = mutableListOf<Snapshot>()
        val repointed = mutableListOf<Pair<Snapshot, Long>>()
        val orphaned = mutableListOf<Snapshot>()
        FIRST_HOLDING_IDS.forEach { (kind, firstId) ->
            val origin = createWallet(owner, kind, "origin")
            val destination = createWallet(owner, kind, "destination")
            val otherWallet = createWallet(other, kind, "other")

            createHolding(kind, firstId, origin)
            createHolding(kind, firstId + 1, origin, frozen = true)
            createHolding(kind, firstId + 2, origin, status = "COMPLETED")
            createHolding(kind, firstId + 3, destination)
            createHolding(kind, firstId + 4, otherWallet)

            (0L..2L).forEach { offset -> kept += recordSnapshots(kind, firstId + offset, origin) }
            kept += recordSnapshots(kind, firstId + 4, otherWallet)
            repointed += recordSnapshots(kind, firstId + 3, origin).map { snapshot -> snapshot to destination }
            orphaned += recordSnapshots(kind, ORPHAN_IDS.getValue(kind), origin)
        }
        assertEquals((kept + repointed.map { (snapshot, _) -> snapshot } + orphaned).toSet(), snapshots())

        dataSource.migrate()

        val expected = kept + repointed.map { (snapshot, walletId) -> snapshot.copy(walletId = walletId) }
        assertEquals(expected.toSet(), snapshots())
    }

    private fun createUser(email: String): Long =
        dsl.fetchSingle("INSERT INTO system.users (email, name) VALUES (?, ?) RETURNING id", email, email)
            .get(0, Long::class.java)!!

    private fun createWallet(userId: Long, kind: String, name: String): Long =
        dsl.fetchSingle(
            "INSERT INTO finances.wallets (user_id, name, kind, currency) VALUES (?, ?, '$kind', 'BRL') RETURNING id",
            userId,
            "$kind $name",
        ).get(0, Long::class.java)!!

    private fun createHolding(
        kind: String,
        id: Long,
        walletId: Long,
        status: String = "ACTIVE",
        frozen: Boolean = false,
    ) {
        val table = HOLDING_TABLES.getValue(kind)
        val typeId = "(SELECT id FROM finances.holding_types WHERE name = '$TYPE_NAME')"
        val columns = when (kind) {
            "STOCKS" -> "ticker, name, holding_type_id" to "'T$id', 'T$id', $typeId"
            "CRYPTO" -> "ticker, name" to "'T$id', 'T$id'"
            else -> "name, holding_type_id" to "'T$id', $typeId"
        }
        dsl.execute(
            "INSERT INTO finances.$table (id, wallet_id, status, frozen, ${columns.first}) " +
                "OVERRIDING SYSTEM VALUE VALUES ($id, $walletId, '$status', $frozen, ${columns.second})",
        )
    }

    private fun recordSnapshots(kind: String, holdingId: Long, walletId: Long): List<Snapshot> =
        SNAPSHOT_DATES.map { date ->
            dsl.execute(
                "INSERT INTO finances.holding_daily_snapshots (kind, holding_id, wallet_id, snapshot_date, cost_basis) " +
                    "VALUES ('$kind', $holdingId, $walletId, '$date', 10)",
            )
            Snapshot(kind, holdingId, walletId, date)
        }

    private fun snapshots(): Set<Snapshot> =
        dsl.fetch("SELECT kind::text, holding_id, wallet_id, snapshot_date FROM finances.holding_daily_snapshots")
            .map { record ->
                Snapshot(
                    record.get(0, String::class.java)!!,
                    record.get(1, Long::class.java)!!,
                    record.get(2, Long::class.java)!!,
                    record.get(3, LocalDate::class.java)!!,
                )
            }
            .toSet()

    private data class Snapshot(val kind: String, val holdingId: Long, val walletId: Long, val date: LocalDate)

    companion object {
        private const val CHANGELOG = "26-1230-clean-up-snapshot-tables.xml"
        private const val TYPE_NAME = "Snapshot Migration Type"
        private val SNAPSHOT_DATES = listOf(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 1, 2))
        private val HOLDING_TABLES =
            mapOf("STOCKS" to "stock_holdings", "CRYPTO" to "crypto_holdings", "FUNDS" to "fund_holdings")
        private val FIRST_HOLDING_IDS = mapOf("STOCKS" to 1001L, "CRYPTO" to 2001L, "FUNDS" to 3001L)
        private val ORPHAN_IDS = mapOf("STOCKS" to 2001L, "CRYPTO" to 3001L, "FUNDS" to 1001L)
    }
}
