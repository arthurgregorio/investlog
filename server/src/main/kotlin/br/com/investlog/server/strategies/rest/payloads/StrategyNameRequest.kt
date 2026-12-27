package br.com.investlog.server.strategies.rest.payloads

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class StrategyNameRequest(
    @field:NotBlank(message = "O nome da estratégia é obrigatório")
    @field:Size(max = 60, message = "O nome da estratégia deve ter no máximo 60 caracteres")
    val name: String,
)
