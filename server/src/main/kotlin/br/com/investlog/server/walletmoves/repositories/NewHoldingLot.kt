package br.com.investlog.server.walletmoves.repositories

import java.math.BigDecimal

data class NewHoldingLot(val holdingId: Long, val quantity: BigDecimal, val price: BigDecimal)
