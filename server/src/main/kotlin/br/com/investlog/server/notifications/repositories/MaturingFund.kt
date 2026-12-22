package br.com.investlog.server.notifications.repositories

import java.math.BigDecimal
import java.time.LocalDate

data class MaturingFund(
    val name: String,
    val walletName: String,
    val walletCurrency: String,
    val currentValue: BigDecimal?,
    val maturityDate: LocalDate,
)
