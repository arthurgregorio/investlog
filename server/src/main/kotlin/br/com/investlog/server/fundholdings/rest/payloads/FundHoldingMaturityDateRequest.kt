package br.com.investlog.server.fundholdings.rest.payloads

import java.time.LocalDate

data class FundHoldingMaturityDateRequest(
    val maturityDate: LocalDate?,
)
