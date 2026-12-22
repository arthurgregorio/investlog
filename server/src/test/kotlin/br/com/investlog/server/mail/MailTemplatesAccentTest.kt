package br.com.investlog.server.mail

import br.com.investlog.server.mail.services.MailTheme
import br.com.investlog.server.notifications.services.FrozenHoldingAlertLine
import br.com.investlog.server.profile.rest.payloads.AccentColor
import org.thymeleaf.context.Context
import java.io.File
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MailTemplatesAccentTest {

    private val mailTemplateEngine = MailTemplateConfiguration().mailTemplateEngine()

    @Test
    fun `the frozen holdings mail paints the badge, the button and the links in the recipient brand color`() {
        val html = render(
            "frozen-holdings-positive",
            mapOf(
                "title" to "1 investimento congelado passou do ganho mínimo",
                "singular" to true,
                "minimumGainPercentage" to "1,00%",
                "lines" to listOf(
                    FrozenHoldingAlertLine(
                        title = "MGLU3",
                        subtitle = "Ações · XP · Magazine Luiza",
                        currentValue = "R$ 11.120,00",
                        gain = "+R$ 412,30",
                        gainPercentage = "+3,85%",
                        newSinceLastAlert = true,
                    )
                ),
            ),
        )

        assertTrue(html.contains("Ações · XP · Magazine Luiza"))
        assertTrue(html.contains("border-radius: 999px; background-color: $YELLOW_BRAND"), html)
        assertTrue(html.contains("background-color: $YELLOW_BRAND; border-radius: 8px"), html)
        assertTrue(html.contains("color: $YELLOW_BRAND; text-decoration: underline"), html)
        assertTrue(html.contains("#1971c2"))
        assertEquals(2, Regex("""R\$ 11\.120,00""").findAll(html).count())
        assertTrue(html.contains(Regex("""class="mail-desktop"[^>]*>R\$ 11\.120,00</td>""")), html)
        assertTrue(html.contains(Regex("""class="mail-phone"[^>]*>.*R\$ 11\.120,00""", RegexOption.DOT_MATCHES_ALL)), html)
        assertNoTealGreen("frozen-holdings-positive")
    }

    @Test
    fun `the account approved mail uses the brand color and keeps the green pill`() {
        val html = render("account-approved", mapOf("userName" to "Maria", "userEmail" to "maria@example.com"))

        assertTrue(html.contains("background-color: $YELLOW_BRAND; border-radius: 8px"), html)
        assertTrue(html.contains("color: $YELLOW_BRAND; text-decoration: underline"), html)
        assertTrue(html.contains("background-color: #e7f5ee"))
        assertNoTealGreen("account-approved")
    }

    @Test
    fun `the pending approval mail uses the brand color and keeps the amber pill`() {
        val html = render(
            "user-pending-approval",
            mapOf(
                "recipientName" to "Arthur",
                "userName" to "Maria Souza",
                "userEmail" to "maria@example.com",
                "signUpMethod" to "Conta Google",
                "createdAt" to "02/11/2026 às 13:05",
            ),
        )

        assertTrue(html.contains("background-color: $YELLOW_BRAND; border-radius: 8px"), html)
        assertTrue(html.contains("color: $YELLOW_BRAND; text-decoration: underline"), html)
        assertTrue(html.contains("background-color: #fbf0d9"))
        assertNoTealGreen("user-pending-approval")
    }

    @Test
    fun `the password recovery mail uses the brand color and keeps the neutral pill`() {
        val html = render(
            "password-recovery",
            mapOf("userName" to "Maria", "recoveryPath" to "/recover-password#token=abc&email=maria%40example.com"),
        )

        assertTrue(html.contains("background-color: $YELLOW_BRAND; border-radius: 8px"), html)
        assertTrue(html.contains("color: $YELLOW_BRAND; text-decoration: underline"), html)
        assertTrue(html.contains("background-color: #eef1f6"))
        assertNoTealGreen("password-recovery")
    }

    @Test
    fun `the password changed mail uses the brand color and keeps the neutral pill`() {
        val html = render(
            "password-changed",
            mapOf("userName" to "Maria", "changedAt" to "21/12/2026 às 14:32", "changeMethod" to "Recuperação de senha"),
        )

        assertTrue(html.contains("background-color: $YELLOW_BRAND; border-radius: 8px"), html)
        assertTrue(html.contains("color: $YELLOW_BRAND; text-decoration: underline"), html)
        assertTrue(html.contains("background-color: #eef1f6"))
        assertNoTealGreen("password-changed")
    }

    @Test
    fun `the test mail uses the brand color on the button and the link`() {
        val html = render("test", emptyMap())

        assertTrue(html.contains("background-color: $YELLOW_BRAND; border-radius: 8px"), html)
        assertTrue(html.contains("color: $YELLOW_BRAND; text-decoration: underline"), html)
        assertNoTealGreen("test")
    }

    @Test
    fun `an account that never chose an accent gets the blue brand color`() {
        val html = render("test", emptyMap(), AccentColor.BLUE)

        assertTrue(html.contains(Regex("""background-color: #206bc4; border-radius: 8px;\s*"[^>]*>\s*<a""")), html)
    }

    @Test
    fun `no mail template carries the old green brand`() {
        val directory = File(checkNotNull(javaClass.getResource("/templates/mail/performance-report.html")).toURI()).parentFile
        val templates = checkNotNull(directory.listFiles { file -> file.extension == "html" })

        assertTrue(templates.size >= 8)
        templates.forEach { template -> assertNoTealGreen(template.nameWithoutExtension) }
    }

    private fun render(templateName: String, variables: Map<String, Any>, accentColor: AccentColor = AccentColor.YELLOW): String {
        val context = Context(Locale.forLanguageTag("pt-BR")).apply {
            setVariables(variables)
            setVariable("subject", "Assunto")
            setVariable("publicUrl", "https://investlog.example.com")
            setVariable("theme", MailTheme.of(accentColor))
        }

        return mailTemplateEngine.process(templateName, context)
    }

    private fun assertNoTealGreen(templateName: String) {
        val source = checkNotNull(javaClass.getResource("/templates/mail/$templateName.html")).readText()

        assertFalse(source.contains("#087f5b"), templateName)
        assertFalse(source.contains("#0ca678"), templateName)
    }

    companion object {
        private const val YELLOW_BRAND = "#8a6508"
    }
}
