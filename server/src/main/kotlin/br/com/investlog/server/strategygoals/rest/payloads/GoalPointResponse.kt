package br.com.investlog.server.strategygoals.rest.payloads

import java.math.BigDecimal
import java.time.LocalDate

data class GoalPointResponse(val date: LocalDate, val real: BigDecimal?, val nominal: BigDecimal?)
