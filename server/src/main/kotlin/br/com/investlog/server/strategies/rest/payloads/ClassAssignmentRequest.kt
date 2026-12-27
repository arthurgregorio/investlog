package br.com.investlog.server.strategies.rest.payloads

import jakarta.validation.Valid
import jakarta.validation.constraints.NotEmpty

data class ClassAssignmentRequest(
    @field:NotEmpty(message = "Selecione ao menos um investimento") val holdings: List<@Valid HoldingReferenceRequest>,
)
