package br.com.investlog.server.strategies.rest.payloads

import br.com.investlog.server.shared.validation.BoundedAmount
import br.com.investlog.server.wallets.rest.payloads.WalletKind
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import java.math.BigDecimal
import java.util.UUID

data class HoldingTargetRequest(
    val kind: WalletKind,
    val holdingId: UUID,
    @field:DecimalMin(value = "0", message = "A meta deve estar entre 0 e 100")
    @field:DecimalMax(value = "100", message = "A meta deve estar entre 0 e 100")
    @field:BoundedAmount
    val targetPercentage: BigDecimal? = null,
)
