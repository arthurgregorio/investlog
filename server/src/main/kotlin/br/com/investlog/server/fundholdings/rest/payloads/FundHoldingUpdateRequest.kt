package br.com.investlog.server.fundholdings.rest.payloads

import br.com.investlog.server.shared.validation.BoundedAmount
import jakarta.validation.constraints.PositiveOrZero
import java.math.BigDecimal

data class FundHoldingUpdateRequest(
    @field:PositiveOrZero
    @field:BoundedAmount
    val currentValue: BigDecimal? = null,
    val frozen: Boolean? = null,
)
