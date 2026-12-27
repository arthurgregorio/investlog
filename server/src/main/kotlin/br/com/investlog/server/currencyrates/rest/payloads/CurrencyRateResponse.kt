package br.com.investlog.server.currencyrates.rest.payloads

import java.math.BigDecimal

data class CurrencyRateResponse(
    val currencyCode: CurrencyCode,
    val rate: BigDecimal,
)
