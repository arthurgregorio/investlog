package br.com.investlog.server.auth.rest.payloads

import jakarta.validation.constraints.Size

data class LoginRequest(
    @field:Size(max = 254, message = "email deve ter no máximo 254 caracteres")
    val email: String,
    val password: String,
    val totpCode: String? = null,
    val trustDevice: Boolean = false,
)
