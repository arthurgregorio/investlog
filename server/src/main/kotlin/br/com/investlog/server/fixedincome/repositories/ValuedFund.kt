package br.com.investlog.server.fixedincome.repositories

import br.com.investlog.server.fundholdings.rest.payloads.FgcCoverage
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class ValuedFund(
    val holdingId: UUID,
    val walletId: UUID,
    val name: String,
    val issuer: String?,
    val fgcCoverage: FgcCoverage?,
    val maturityDate: LocalDate?,
    val value: BigDecimal,
)
