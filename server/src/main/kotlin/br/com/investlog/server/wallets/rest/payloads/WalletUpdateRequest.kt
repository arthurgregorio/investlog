package br.com.investlog.server.wallets.rest.payloads

import jakarta.validation.constraints.NotBlank

data class WalletUpdateRequest(
    @field:NotBlank(message = "O nome da carteira é obrigatório")
    val name: String
)
