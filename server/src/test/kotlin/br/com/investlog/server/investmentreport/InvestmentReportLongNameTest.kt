package br.com.investlog.server.investmentreport

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.createHoldingType
import br.com.investlog.server.createWallet
import br.com.investlog.server.postStockHolding
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.PDFTextStripperByArea
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.returnResult
import java.awt.geom.Rectangle2D
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class InvestmentReportLongNameTest : BaseIntegrationTest() {

    @BeforeAll
    fun setup() {
        val walletId = createWallet("Pdf Long Names", "STOCKS", "BRL")

        TYPE_LABELS.forEachIndexed { typeIndex, typeLabel ->
            val typeId = createHoldingType(typeLabel, "STOCKS")
            repeat(POSITIONS_PER_TYPE) { index ->
                postStockHolding(walletId, typeId, "LN${typeIndex}X$index", "2025-01-15", "1", "10", currentPrice = "10", name = LONG_NAME)
            }
        }
    }

    @Test
    fun `GET report pdf wraps long names, keeps each row on one page and points the summary at the right pages`() {
        val pages = pdfPages()
        val nameColumns = pages.map { page -> page.nameColumn }
        val positionCount = TYPE_LABELS.size * POSITIONS_PER_TYPE

        assertEquals(positionCount, nameColumns.sumOf { column -> occurrences(column, FIRST_WORD) })
        assertEquals(positionCount, nameColumns.sumOf { column -> occurrences(column, LAST_WORD) })
        nameColumns.forEach { column -> assertEquals(occurrences(column, FIRST_WORD), occurrences(column, LAST_WORD)) }
        assertTrue(pages.size > 2)

        TYPE_LABELS.forEach { typeLabel ->
            val summaryLine = pages.first().text.lines().single { line -> line.startsWith("$typeLabel $POSITIONS_PER_TYPE ") }
            val pageNumber = summaryLine.trim().substringAfterLast(" ").toInt()

            assertContains(pages[pageNumber - 1].text, "$typeLabel · $POSITIONS_PER_TYPE posições")
        }
    }

    private fun pdfPages(): List<PdfPage> {
        val pdf = apiClient.get()
            .uri("/private/v1/holdings/report/pdf")
            .exchange()
            .expectStatus().isOk()
            .expectHeader().contentType(MediaType.APPLICATION_PDF)
            .returnResult<ByteArray>()
            .responseBody!!

        return Loader.loadPDF(pdf).use { document ->
            (1..document.numberOfPages).map { pageNumber ->
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                    startPage = pageNumber
                    endPage = pageNumber
                }
                val area = PDFTextStripperByArea().apply {
                    sortByPosition = true
                    addRegion(NAME_COLUMN, NAME_COLUMN_BOUNDS)
                    extractRegions(document.getPage(pageNumber - 1))
                }

                PdfPage(stripper.getText(document), area.getTextForRegion(NAME_COLUMN))
            }
        }
    }

    private fun occurrences(text: String, token: String): Int = Regex("\\b${Regex.escape(token)}\\b").findAll(text).count()

    private data class PdfPage(val text: String, val nameColumn: String)

    companion object {
        private const val NAME_COLUMN = "name"
        private val NAME_COLUMN_BOUNDS = Rectangle2D.Float(0f, 0f, 194f, 596f)
        private const val FIRST_WORD = "Vanguard"
        private const val LAST_WORD = "Securities"
        private const val LONG_NAME = "Vanguard Intermediate-Term Corporate Bond Index Fund Exchange Traded Securities"
        private const val POSITIONS_PER_TYPE = 15
        private val TYPE_LABELS = listOf("Pdf Nome Longo A", "Pdf Nome Longo B")
    }
}
