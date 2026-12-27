package br.com.investlog.server.strategygoals.rest.payloads

import com.fasterxml.jackson.annotation.JsonUnwrapped

data class StrategyGoalResponse(
    val goal: GoalResponse?,
    @get:JsonUnwrapped
    val progress: GoalProgressResponse? = null,
)
