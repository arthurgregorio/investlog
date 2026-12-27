package br.com.investlog.server.shared.security

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.SharedStateReset
import br.com.investlog.server.migrate
import br.com.investlog.server.rollbackFrom
import org.jooq.DSLContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Order
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.dao.DataIntegrityViolationException
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class UniqueUserEmailMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var dsl: DSLContext

    @Autowired
    lateinit var applicationContext: ApplicationContext

    @BeforeEach
    fun resetSharedState() {
        SharedStateReset(applicationContext as ConfigurableApplicationContext).reset()
    }

    @AfterEach
    fun removeAccountsAndMigrate() {
        dsl.execute("DELETE FROM system.users WHERE name = 'Gêmea'")
        dataSource.migrate()
    }

    @Test
    @Order(1)
    fun `the migration stops listing the ids of the accounts whose e-mails differ only by case or spaces`() {
        dataSource.rollbackFrom(CHANGELOG)
        val (original, twin, otherOriginal, otherTwin) = insertClashingAccounts()

        val failure = assertFailsWith<Exception> { dataSource.migrate() }

        val message = generateSequence<Throwable>(failure) { it.cause }.joinToString(" ") { it.message.orEmpty() }
        assertTrue(message.contains("[$original, $twin] [$otherOriginal, $otherTwin]"), message)
        assertTrue(message.contains("differ only by letter case"), message)
        assertEquals(0, indexCount())
        assertEquals(" Gemea@Example.com ", emailOf(twin))
    }

    @Test
    @Order(2)
    fun `once the accounts are told apart, the migration trims the e-mails and refuses a second one in another case`() {
        dataSource.rollbackFrom(CHANGELOG)
        insertClashingAccounts()
        assertFailsWith<Exception> { dataSource.migrate() }

        dsl.execute("DELETE FROM system.users WHERE email IN (' Gemea@Example.com ', 'OUTRA@example.com')")
        val padded = insertUser(" \tEspacada@Example.com\n")

        dataSource.migrate()

        assertEquals(1, indexCount())
        assertEquals("Espacada@Example.com", emailOf(padded))
        assertFailsWith<DataIntegrityViolationException> { insertUser("GEMEA@example.com") }
    }

    @Test
    @Order(3)
    fun `rolling back drops the index`() {
        insertUser("gemea@example.com")
        dataSource.rollbackFrom(CHANGELOG)

        assertEquals(0, indexCount())
        val twin = insertUser("GEMEA@example.com")

        dsl.execute("DELETE FROM system.users WHERE id = $twin")
        dataSource.migrate()
        assertEquals(1, indexCount())
    }

    private fun insertClashingAccounts(): List<Long> =
        listOf("gemea@example.com", " Gemea@Example.com ", "outra@example.com", "OUTRA@example.com").map(::insertUser)

    private fun insertUser(email: String): Long =
        dsl.fetchSingle("INSERT INTO system.users (email, name) VALUES (?, 'Gêmea') RETURNING id", email)
            .get(0, Long::class.java)!!

    private fun emailOf(id: Long): String =
        dsl.fetchSingle("SELECT email FROM system.users WHERE id = ?", id).get(0, String::class.java)!!

    private fun indexCount(): Int =
        dsl.fetchSingle("SELECT count(*) FROM pg_indexes WHERE schemaname = 'system' AND indexname = 'users_lower_email_key'")
            .get(0, Int::class.java)!!

    companion object {
        private const val CHANGELOG = "26-1300-unique-lower-user-email.xml"
    }
}
