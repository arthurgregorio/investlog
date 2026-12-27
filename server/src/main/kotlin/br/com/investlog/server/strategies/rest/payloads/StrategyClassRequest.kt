package br.com.investlog.server.strategies.rest.payloads

import br.com.investlog.server.shared.validation.BoundedAmount
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.util.UUID

data class StrategyClassRequest(
    val id: UUID? = null,
    @field:NotBlank(message = "O nome da classe é obrigatório")
    @field:Size(max = 60, message = "O nome da classe deve ter no máximo 60 caracteres")
    val name: String,
    @field:NotNull
    @field:DecimalMin(value = "0", message = "A meta deve estar entre 0 e 100")
    @field:DecimalMax(value = "100", message = "A meta deve estar entre 0 e 100")
    @field:BoundedAmount
    val targetPercentage: BigDecimal,
)
