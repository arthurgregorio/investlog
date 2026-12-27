package br.com.investlog.server.strategies.repositories

import java.math.BigDecimal

data class StrategyClassDraft(
    val id: Long?,
    val name: String,
    val targetPercentage: BigDecimal,
    val position: Int,
)
