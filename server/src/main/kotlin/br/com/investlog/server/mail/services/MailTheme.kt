package br.com.investlog.server.mail.services

import br.com.investlog.server.profile.rest.payloads.AccentColor

data class MailTheme(
    val tile: String,
    val brand: String,
) {

    companion object {
        fun of(accentColor: AccentColor): MailTheme = when (accentColor) {
            AccentColor.BLUE -> MailTheme(tile = "#206bc4", brand = "#206bc4")
            AccentColor.INDIGO -> MailTheme(tile = "#4263eb", brand = "#3950c8")
            AccentColor.TEAL -> MailTheme(tile = "#0ca678", brand = "#087f5b")
            AccentColor.YELLOW -> MailTheme(tile = "#b8860b", brand = "#8a6508")
        }
    }
}
