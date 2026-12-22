package br.com.investlog.server.stockincome.rest.payloads

import java.util.UUID

data class IncomeHoldingResponse(
    val id: UUID,
    val walletId: UUID,
    val walletName: String,
    val walletCurrency: String,
    val ticker: String,
    val name: String,
    val status: String,
)
