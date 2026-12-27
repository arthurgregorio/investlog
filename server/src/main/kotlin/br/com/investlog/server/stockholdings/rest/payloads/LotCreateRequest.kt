package br.com.investlog.server.stockholdings.rest.payloads

import br.com.investlog.server.shared.validation.BoundedUnitValue
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.PositiveOrZero
import java.math.BigDecimal
import java.time.LocalDate

data class LotCreateRequest(
    @field:NotNull val lotDate: LocalDate,
    @field:NotNull
    @field:Positive(message = "A quantidade deve ser maior que zero")
    @field:BoundedUnitValue
    val quantity: BigDecimal,
    @field:NotNull
    @field:PositiveOrZero(message = "O preço unitário não pode ser negativo")
    @field:BoundedUnitValue
    val price: BigDecimal,
)
