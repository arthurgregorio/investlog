package br.com.investlog.server.wallets.rest.payloads

import br.com.investlog.server.currencyrates.rest.payloads.CurrencyCode
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull

data class WalletCreateRequest(
    @field:NotBlank(message = "O nome da carteira é obrigatório")
    val name: String,
    @field:NotNull
    val kind: WalletKind,
    val currency: CurrencyCode
)
