package br.com.investlog.server.stockincome.rest.payloads

data class IncomeLineError(
    val index: Int,
    val message: String,
)
