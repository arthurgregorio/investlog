package br.com.investlog.server.cryptoholdings.rest.payloads

import br.com.investlog.server.shared.validation.HOLDING_NAME_TOO_LONG
import br.com.investlog.server.shared.validation.MAXIMUM_HOLDING_NAME_LENGTH
import br.com.investlog.server.shared.validation.TrimmedStringDeserializer
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import tools.jackson.databind.annotation.JsonDeserialize
import java.util.UUID

data class CryptoHoldingDetailsRequest(
    @field:JsonDeserialize(using = TrimmedStringDeserializer::class)
    @field:NotBlank(message = "nome é obrigatório")
    @field:Size(max = MAXIMUM_HOLDING_NAME_LENGTH, message = HOLDING_NAME_TOO_LONG)
    val name: String,
    val typeId: UUID? = null,
    val segmentId: UUID? = null,
    val strategyClassId: UUID? = null,
)
