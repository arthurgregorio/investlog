package br.com.investlog.server.cryptoholdings.rest.payloads

import br.com.investlog.server.shared.validation.BoundedUnitValue
import jakarta.validation.constraints.PositiveOrZero
import java.math.BigDecimal

data class CryptoHoldingUpdateRequest(
    @field:PositiveOrZero(message = "O preço atual não pode ser negativo")
    @field:BoundedUnitValue
    val currentPrice: BigDecimal? = null,
    val frozen: Boolean? = null,
)
