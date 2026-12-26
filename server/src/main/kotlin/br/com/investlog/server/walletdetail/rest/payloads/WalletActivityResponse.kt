package br.com.investlog.server.walletdetail.rest.payloads

data class WalletActivityResponse(
    val transactionCount: Int,
    val walletAgeInDays: Long?,
    val investmentCount: Int,
)
