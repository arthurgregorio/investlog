package br.com.investlog.server.stockholdings.rest.payloads

import br.com.investlog.server.shared.validation.BoundedUnitValue
import br.com.investlog.server.shared.validation.HOLDING_NAME_TOO_LONG
import br.com.investlog.server.shared.validation.MAXIMUM_HOLDING_NAME_LENGTH
import br.com.investlog.server.shared.validation.TrimmedStringDeserializer
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.PositiveOrZero
import jakarta.validation.constraints.Size
import tools.jackson.databind.annotation.JsonDeserialize
import java.math.BigDecimal
import java.util.UUID

data class StockHoldingCreateRequest(
    @field:NotNull val typeId: UUID,
    val segmentId: UUID? = null,
    val strategyClassId: UUID? = null,
    @field:NotBlank(message = "O ticker é obrigatório")
    @field:Pattern(regexp = "^[A-Za-z0-9]+$", message = "ticker deve conter apenas letras e números")
    val ticker: String,
    @field:JsonDeserialize(using = TrimmedStringDeserializer::class)
    @field:Size(max = MAXIMUM_HOLDING_NAME_LENGTH, message = HOLDING_NAME_TOO_LONG)
    val name: String? = null,
    @field:PositiveOrZero(message = "O preço atual não pode ser negativo")
    @field:BoundedUnitValue
    val currentPrice: BigDecimal? = null,
    @field:Valid @field:NotNull val lot: LotCreateRequest,
)
