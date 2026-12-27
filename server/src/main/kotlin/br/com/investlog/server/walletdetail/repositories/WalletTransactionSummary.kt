package br.com.investlog.server.walletdetail.repositories

import java.time.LocalDate

data class WalletTransactionSummary(
    val count: Int,
    val earliestDate: LocalDate?,
)
