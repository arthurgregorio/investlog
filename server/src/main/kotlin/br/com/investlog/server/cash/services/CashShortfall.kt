package br.com.investlog.server.cash.services

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class CashShortfall(
    val walletName: String,
    val date: LocalDate,
    val available: BigDecimal,
    val currency: String,
) {
    val formattedDate: String
        get() = date.format(DATE_FORMAT)

    private companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    }
}
