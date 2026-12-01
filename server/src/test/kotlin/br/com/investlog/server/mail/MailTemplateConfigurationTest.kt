package br.com.investlog.server.mail

import br.com.investlog.server.mail.services.MailPlainText
import br.com.investlog.server.mail.services.MailTheme
import br.com.investlog.server.profile.rest.payloads.AccentColor
import org.thymeleaf.context.Context
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MailTemplateConfigurationTest {

    private val mailTemplateEngine = MailTemplateConfiguration().mailTemplateEngine()

    @Test
    fun `a template passes an empty footer to the layout with an empty fragment`() {
        val html = mailTemplateEngine.process("layout-without-footer", contextFor(AccentColor.BLUE))

        assertTrue(html.contains("<title>Sem rodapé</title>"))
        assertTrue(html.contains("<p>Olá, Maria</p>"))
        assertTrue(html.contains("InvestLog · <a href=\"https://investlog.example.com\""))
        assertFalse(html.contains("th:replace"))
        assertFalse(html.contains("th:text"))
    }

    @Test
    fun `the shell is a 680px fluid column with 40px padding`() {
        val html = mailTemplateEngine.process("layout-without-footer", contextFor(AccentColor.BLUE))

        assertTrue(html.contains("width: 100%; max-width: 680px;"))
        assertTrue(html.contains("padding: 40px 24px;"))
        assertTrue(html.contains("class=\"mail-shell-card\" style=\"padding: 40px;"))
    }

    @Test
    fun `every accent renders its tile and brand colors and no hard-coded green`() {
        AccentColor.entries.forEach { accentColor ->
            val theme = MailTheme.of(accentColor)

            val html = mailTemplateEngine.process("layout-without-footer", contextFor(accentColor))

            assertTrue(html.contains("background-color: ${theme.tile}; border-radius: 8px;"), "tile of $accentColor")
            assertTrue(html.contains("<span style=\"color: ${theme.brand};\">Log</span>"), "wordmark of $accentColor")
            assertTrue(html.contains("color: ${theme.brand}; text-decoration: underline;"), "footer link of $accentColor")
            if (accentColor != AccentColor.TEAL) {
                assertFalse(html.contains("#087f5b"), "green brand leaked into $accentColor")
                assertFalse(html.contains("#0ca678"), "green tile leaked into $accentColor")
            }
        }
    }

    @Test
    fun `the default accent renders blue`() {
        val html = mailTemplateEngine.process("layout-without-footer", contextFor(AccentColor.BLUE))

        assertTrue(html.contains("background-color: #206bc4; border-radius: 8px;"))
        assertTrue(html.contains("<span style=\"color: #206bc4;\">Log</span>"))
    }

    @Test
    fun `the button fragment renders with the brand color and is not part of the layout`() {
        val withoutButton = mailTemplateEngine.process("layout-without-footer", contextFor(AccentColor.INDIGO))
        val html = mailTemplateEngine.process("layout-with-button", contextFor(AccentColor.INDIGO))

        assertFalse(withoutButton.contains("Abrir o InvestLog"))
        assertEquals(1, Regex("Abrir o InvestLog").findAll(html).count())
        assertTrue(html.contains("background-color: #3950c8; border-radius: 8px;"))
        assertTrue(html.contains("href=\"https://investlog.example.com\""))
        assertTrue(html.contains("padding: 13px 24px;"))
    }

    @Test
    fun `the head style block carries the phone classes inside the 480px media query`() {
        val html = mailTemplateEngine.process("layout-without-footer", contextFor(AccentColor.BLUE))
        val styleBlock = html.substringAfter("<style").substringBefore("</style>")

        assertTrue(styleBlock.contains("@media only screen and (max-width: 480px)"))
        listOf("mail-desktop", "mail-phone", "mail-stack", "mail-gap").forEach { className ->
            assertTrue(styleBlock.substringAfter("@media").contains(".$className"), className)
        }
        assertTrue(html.indexOf("<style") < html.indexOf("</head>"))
    }

    @Test
    fun `the style block never reaches the plain-text part`() {
        val plainText = MailPlainText.from(mailTemplateEngine.process("layout-without-footer", contextFor(AccentColor.BLUE)))

        assertFalse(plainText.contains("@media"))
        assertFalse(plainText.contains("mail-desktop"))
        assertTrue(plainText.contains("Olá, Maria"))
    }

    private fun contextFor(accentColor: AccentColor) = Context(Locale.forLanguageTag("pt-BR")).apply {
        setVariable("subject", "Sem rodapé")
        setVariable("publicUrl", "https://investlog.example.com")
        setVariable("greeting", "Olá, Maria")
        setVariable("theme", MailTheme.of(accentColor))
    }
}
