package br.com.investlog.server.walletmoves.repositories

import java.math.BigDecimal

data class WalletMoveRecord(
    val holding: MovableHolding,
    val destinationHolding: HoldingReference,
    val quantity: BigDecimal?,
)
