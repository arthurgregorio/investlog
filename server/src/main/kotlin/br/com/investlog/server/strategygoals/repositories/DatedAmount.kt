package br.com.investlog.server.strategygoals.repositories

import java.math.BigDecimal
import java.time.LocalDate

data class DatedAmount(val date: LocalDate, val amount: BigDecimal)
