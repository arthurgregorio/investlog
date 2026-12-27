package br.com.investlog.server.currencyrates

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.migrate
import br.com.investlog.server.rollbackFrom
import org.jooq.DSLContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.math.BigDecimal
import javax.sql.DataSource

class CurrencyRateBaseMigrationTest : BaseIntegrationTest() {

    @Autowired
    lateinit var dataSource: DataSource

    @Autowired
    lateinit var dsl: DSLContext

    @Test
    fun `leaves the rows untouched when BRL is already 1`() {
        prepareRates("BRL" to "1", "USD" to "5.1234", base = "BRL")
        val rows = rows()

        dataSource.migrate()

        assertEquals(rows, rows())
    }

    @Test
    fun `divides every rate by the BRL rate and survives a rollback`() {
        prepareRates("BRL" to "2", "USD" to "5", base = "BRL")

        dataSource.migrate()

        assertEquals(rates("BRL" to "1", "USD" to "2.5"), rates())

        dataSource.rollbackFrom(CHANGELOG)

        assertEquals("BRL", dsl.fetchValue("SELECT currency_code FROM finances.currency_rates WHERE is_base"))
        dataSource.migrate()
        assertEquals(rates("BRL" to "1", "USD" to "2.5"), rates())
    }

    @Test
    fun `restates USD based rates in BRL`() {
        prepareRates("USD" to "1", "BRL" to "0.2", base = "USD")

        dataSource.migrate()

        assertEquals(rates("BRL" to "1", "USD" to "5"), rates())
    }

    @Test
    fun `inserts the BRL rate when it is missing`() {
        prepareRates("USD" to "5", base = "USD")

        dataSource.migrate()

        assertEquals(rates("BRL" to "1", "USD" to "5"), rates())
    }

    private fun prepareRates(vararg prepared: Pair<String, String>, base: String) {
        dataSource.rollbackFrom(CHANGELOG)
        dsl.execute("DELETE FROM finances.currency_rates")
        prepared.forEach { (currencyCode, rate) ->
            dsl.execute(
                "INSERT INTO finances.currency_rates (currency_code, rate, is_base) " +
                    "VALUES ('$currencyCode', $rate, ${currencyCode == base})",
            )
        }
    }

    private fun rates(): Map<String, BigDecimal> =
        dsl.fetch("SELECT currency_code, rate FROM finances.currency_rates").associate { record ->
            record.get(0, String::class.java)!! to record.get(1, BigDecimal::class.java)!!.stripTrailingZeros()
        }

    private fun rates(vararg expected: Pair<String, String>): Map<String, BigDecimal> =
        expected.associate { (currencyCode, rate) -> currencyCode to BigDecimal(rate).stripTrailingZeros() }

    private fun rows(): List<String> =
        dsl.fetch("SELECT external_id, currency_code, rate, updated_at FROM finances.currency_rates ORDER BY currency_code")
            .map { record -> record.intoList().joinToString() }

    companion object {
        private const val CHANGELOG = "26-1700-drop-currency-rates-base.xml"
    }
}
