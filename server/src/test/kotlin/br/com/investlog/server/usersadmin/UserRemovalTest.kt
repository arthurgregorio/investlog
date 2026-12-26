package br.com.investlog.server.usersadmin

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.migrate
import br.com.investlog.server.rollbackFrom
import br.com.investlog.server.shared.security.UserRepository
import org.awaitility.Awaitility.await
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class UserRemovalTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    @Autowired
    lateinit var userRepository: UserRepository

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var dsl: DSLContext

    private data class Account(val id: Long, val externalId: UUID)

    private data class Removal(val status: Int, val detail: Any?)

    private data class ForeignKey(val table: String, val column: String, val deleteRule: String)

    @Test
    fun `a user with a wallet is not removed and nothing of theirs changes`() {
        val account = accountWithDevicesAndPreferences("com-carteira@example.com")
        insertWallet(account)

        assertRefusedWithoutChanges(account)
    }

    @Test
    fun `a user with a strategy other than the default one is not removed and nothing of theirs changes`() {
        val account = accountWithDevicesAndPreferences("com-estrategia@example.com")
        dsl.execute("INSERT INTO finances.strategies (user_id, name) VALUES (?, 'Aposentadoria')", account.id)

        assertRefusedWithoutChanges(account)
    }

    @Test
    fun `a user with only the default strategy, trusted devices and preferences is removed without a trace`() {
        val account = accountWithDevicesAndPreferences("sem-dados@example.com")
        dsl.execute(
            "INSERT INTO system.password_recovery_attempts (user_id, token_hash, expires_at) VALUES (?, 'hash-removido', now())",
            account.id,
        )

        assertEquals(204, remove(account).status)

        assertEquals(0, count("SELECT count(*) FROM system.users WHERE id = ?", account.id))
        foreignKeysToUsers().forEach { foreignKey ->
            assertEquals(0, count("SELECT count(*) FROM ${foreignKey.table} WHERE ${foreignKey.column} = ?", account.id), foreignKey.table)
        }
    }

    @Test
    fun `a strategy created while the removal is running is not deleted with the user`() {
        val account = accountWithDevicesAndPreferences("em-paralelo@example.com")

        val removal = dataSource.connection.use { connection ->
            connection.autoCommit = false
            connection.prepareStatement("INSERT INTO finances.strategies (user_id, name) VALUES (?, 'Nova')").use { statement ->
                statement.setLong(1, account.id)
                statement.executeUpdate()
            }

            val pending = CompletableFuture.supplyAsync { remove(account) }
            await().atMost(Duration.ofSeconds(20)).until {
                count("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'") > 0
            }
            assertFalse(pending.isDone)
            connection.commit()
            pending
        }.get(20, TimeUnit.SECONDS)

        assertEquals(Removal(409, REFUSAL), removal)
        assertEquals(1, count("SELECT count(*) FROM finances.strategies WHERE user_id = ? AND NOT is_default", account.id))
    }

    @Test
    fun `only wallets keep a foreign key that refuses the removal, and rolling back restores the devices one`() {
        val expected = setOf("finances.wallets")

        assertEquals(expected, tablesRefusingRemoval())

        dataSource.rollbackFrom(CHANGELOG)
        assertEquals(expected + "system.trusted_devices", tablesRefusingRemoval())

        dataSource.migrate()
        assertEquals(expected, tablesRefusingRemoval())
    }

    private fun assertRefusedWithoutChanges(account: Account) {
        val before = rowsOf(account)

        assertEquals(Removal(409, REFUSAL), remove(account))

        assertEquals(before, rowsOf(account))
    }

    private fun accountWithDevicesAndPreferences(email: String): Account {
        val user = userRepository.createLocalUser("Removível", email, "hash")
        dsl.execute(
            "INSERT INTO system.trusted_devices (user_id, token_hash, label, expires_at) VALUES (?, ?, 'Notebook', now())",
            user.id,
            "token-$email",
        )
        dsl.execute("INSERT INTO system.notification_preferences (user_id, updated_at) VALUES (?, now())", user.id)
        return Account(user.id, user.externalId)
    }

    private fun insertWallet(account: Account) {
        dsl.execute("INSERT INTO finances.wallets (user_id, name, kind, currency) VALUES (?, 'Ações', 'STOCKS', 'BRL')", account.id)
    }

    private fun remove(account: Account): Removal {
        val result = restTestClient.delete()
            .uri("/private/v1/users/${account.externalId}")
            .exchange()
            .returnResult<Map<String, Any?>>()
        return Removal(result.status.value(), result.responseBody?.get("detail"))
    }

    private fun rowsOf(account: Account): Map<String, String> =
        (foreignKeysToUsers().map { foreignKey -> foreignKey.table to foreignKey.column } + ("system.users" to "id"))
            .associate { (table, column) ->
                table to dsl.fetch("SELECT * FROM $table WHERE $column = ? ORDER BY 1", account.id).formatCSV()
            }

    private fun tablesRefusingRemoval(): Set<String> =
        foreignKeysToUsers().filter { foreignKey -> foreignKey.deleteRule == NO_DELETE_RULE }.map { foreignKey -> foreignKey.table }.toSet()

    private fun foreignKeysToUsers(): List<ForeignKey> =
        dsl.fetch(
            """
            SELECT constraints.conrelid::regclass::text, columns.attname, constraints.confdeltype::text
            FROM pg_constraint AS constraints
            JOIN pg_attribute AS columns ON columns.attrelid = constraints.conrelid AND columns.attnum = constraints.conkey[1]
            WHERE constraints.contype = 'f' AND constraints.confrelid = 'system.users'::regclass
            """.trimIndent()
        ).map { record ->
            ForeignKey(
                table = record.get(0, String::class.java)!!,
                column = record.get(1, String::class.java)!!,
                deleteRule = record.get(2, String::class.java)!!,
            )
        }

    private fun count(query: String, vararg bindings: Any): Int =
        dsl.fetchSingle(query, *bindings).get(0, Int::class.java)!!

    companion object {
        private const val CHANGELOG = "26-1310-cascade-trusted-devices.xml"
        private const val NO_DELETE_RULE = "a"
        private const val REFUSAL = "Este usuário ainda tem carteiras ou estratégias e não pode ser removido. " +
            "Ele precisa excluir esses dados antes. Enquanto isso, você pode bloqueá-lo."
    }
}
