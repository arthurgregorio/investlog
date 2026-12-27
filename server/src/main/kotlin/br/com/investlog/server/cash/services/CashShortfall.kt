package br.com.investlog.server.cash.services

import br.com.investlog.server.cash.repositories.CashReplayEvent
import br.com.investlog.server.shared.utils.DATE_FORMAT
import java.math.BigDecimal
import java.time.LocalDate

data class CashShortfall(
    val walletName: String,
    val eventType: String,
    val date: LocalDate,
    val available: BigDecimal,
    val currency: String,
) {
    val formattedDate: String
        get() = date.format(DATE_FORMAT)

    val operationName: String
        get() = if (eventType == CashReplayEvent.WITHDRAWAL) "o resgate" else "a transferência ou o saque"
}
