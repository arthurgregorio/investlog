package br.com.investlog.server.auth.rest.payloads

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class ForgotPasswordRequest(
    @field:NotBlank(message = "email não pode estar em branco")
    @field:Size(max = 254, message = "email deve ter no máximo 254 caracteres")
    val email: String,
)
