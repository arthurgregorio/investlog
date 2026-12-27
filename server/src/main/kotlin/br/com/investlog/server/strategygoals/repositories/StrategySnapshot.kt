package br.com.investlog.server.strategygoals.repositories

import java.math.BigDecimal
import java.time.LocalDate

data class StrategySnapshot(
    val strategyId: Long,
    val date: LocalDate,
    val value: BigDecimal,
    val moneyIn: BigDecimal,
    val moneyOut: BigDecimal,
    val returnIndex: BigDecimal,
)
