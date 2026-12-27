package br.com.investlog.server.stockholdings.rest.payloads

import br.com.investlog.server.shared.validation.BoundedUnitValue
import jakarta.validation.constraints.PositiveOrZero
import java.math.BigDecimal

data class StockHoldingUpdateRequest(
    @field:PositiveOrZero(message = "O preço atual não pode ser negativo")
    @field:BoundedUnitValue
    val currentPrice: BigDecimal? = null,
    val frozen: Boolean? = null,
)
