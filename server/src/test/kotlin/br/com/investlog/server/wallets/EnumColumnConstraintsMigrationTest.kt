package br.com.investlog.server.wallets

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import br.com.investlog.server.migrate
import br.com.investlog.server.rollbackFrom
import org.jooq.DSLContext
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Order
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import javax.sql.DataSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class EnumColumnConstraintsMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var dsl: DSLContext

    @BeforeEach
    fun removeEveryWallet() {
        dsl.truncate(WALLETS).cascade().execute()
    }

    @Test
    @Order(1)
    fun `migrates a database that already has wallets in EUR and in lowercase usd`() {
        try {
            dataSource.rollbackFrom(CHANGELOG)
            insertWallet("Europa", "EUR")
            insertWallet("Exterior", "usd")
        } finally {
            dataSource.migrate()
        }

        assertEquals("EUR", currencyOf("Europa"))
        assertEquals("USD", currencyOf("Exterior"))
    }

    @Test
    @Order(2)
    fun `a wallet left in another currency cannot be written until its currency is corrected`() {
        try {
            dataSource.rollbackFrom(CHANGELOG)
            insertWallet("Europa", "EUR")
        } finally {
            dataSource.migrate()
        }

        assertFailsWith<DataIntegrityViolationException> {
            dsl.execute("UPDATE finances.wallets SET name = 'Velho Continente' WHERE name = 'Europa'")
        }

        dsl.execute("UPDATE finances.wallets SET currency = 'BRL' WHERE name = 'Europa'")

        assertEquals("BRL", currencyOf("Europa"))
    }

    @Test
    @Order(3)
    fun `the database refuses an unknown currency, role, status or login provider`() {
        assertFailsWith<DataIntegrityViolationException> { insertWallet("Libra", "GBP") }
        assertFailsWith<DataIntegrityViolationException> { insertWallet("Minúscula", "brl") }

        UNKNOWN_USER_VALUES.forEach { (column, value) ->
            assertFailsWith<DataIntegrityViolationException>(column) {
                dsl.execute("UPDATE system.users SET $column = '$value'")
            }
        }
    }

    @Test
    @Order(4)
    fun `rolling back removes the constraints`() {
        try {
            dataSource.rollbackFrom(CHANGELOG)

            insertWallet("Libra", "GBP")
            UNKNOWN_USER_VALUES.forEach { (column, value) ->
                val previous = dsl.fetchSingle("SELECT $column FROM system.users ORDER BY id LIMIT 1").get(0, String::class.java)!!
                dsl.execute("UPDATE system.users SET $column = '$value'")
                dsl.execute("UPDATE system.users SET $column = '$previous'")
            }
        } finally {
            dataSource.migrate()
        }
        assertEquals("GBP", currencyOf("Libra"))
    }

    private fun insertWallet(name: String, currency: String) {
        dsl.execute(
            "INSERT INTO finances.wallets (user_id, name, kind, currency) SELECT MIN(id), ?, 'STOCKS', ? FROM system.users",
            name,
            currency,
        )
    }

    private fun currencyOf(name: String): String =
        dsl.fetchSingle("SELECT currency FROM finances.wallets WHERE name = ?", name).get(0, String::class.java)!!

    companion object {
        private const val CHANGELOG = "26-1320-constrain-enum-columns.xml"
        private val UNKNOWN_USER_VALUES = listOf(
            "preferred_currency" to "EUR",
            "role" to "OWNER",
            "status" to "REJECTED",
            "auth_provider" to "GITHUB",
        )
    }
}
