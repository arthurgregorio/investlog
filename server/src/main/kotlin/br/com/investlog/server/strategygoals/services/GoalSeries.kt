package br.com.investlog.server.strategygoals.services

import br.com.investlog.server.strategygoals.rest.payloads.GoalPointResponse

data class GoalSeries(
    val actual: List<GoalPointResponse>,
    val planned: List<GoalPointResponse>,
    val projection: List<GoalPointResponse>,
)
