package br.com.investlog.server.walletmoves.repositories

import java.math.BigDecimal

data class NewHoldingContribution(val holdingId: Long, val amount: BigDecimal)
