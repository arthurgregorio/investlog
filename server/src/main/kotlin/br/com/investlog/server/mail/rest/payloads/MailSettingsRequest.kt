package br.com.investlog.server.mail.rest.payloads

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern

data class MailSettingsRequest(
    @field:NotBlank(message = "O servidor é obrigatório")
    val host: String,
    @field:NotNull(message = "A porta deve ser um número entre 1 e 65535")
    @field:Min(value = 1, message = "A porta deve estar entre 1 e 65535")
    @field:Max(value = 65535, message = "A porta deve estar entre 1 e 65535")
    val port: Int?,
    val security: MailSecurity,
    val username: String? = null,
    val password: String? = null,
    @field:NotBlank(message = "O e-mail do remetente é obrigatório")
    @field:Email(message = "O e-mail do remetente deve ser um e-mail válido")
    val fromAddress: String,
    val fromName: String? = null,
    @field:NotBlank(message = "A URL pública é obrigatória")
    @field:Pattern(regexp = "^(\\s*|https?://[^\\s/?#]+[^\\s]*)$", message = "A URL pública deve começar com http:// ou https://")
    val publicUrl: String,
)
