package br.com.investlog.server.strategygoals.rest

import br.com.investlog.server.strategygoals.rest.payloads.GoalSummaryResponse
import br.com.investlog.server.strategygoals.services.GoalProgressService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/goals")
class GoalController(private val goalProgressService: GoalProgressService) {

    @GetMapping
    fun findAll(): ResponseEntity<List<GoalSummaryResponse>> = ResponseEntity.ok(goalProgressService.summaries())
}
