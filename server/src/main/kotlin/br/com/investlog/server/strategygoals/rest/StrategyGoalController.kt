package br.com.investlog.server.strategygoals.rest

import br.com.investlog.server.strategygoals.rest.payloads.GoalResponse
import br.com.investlog.server.strategygoals.rest.payloads.StrategyGoalRequest
import br.com.investlog.server.strategygoals.rest.payloads.StrategyGoalResponse
import br.com.investlog.server.strategygoals.services.StrategyGoalService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/strategies/{strategyId}/goal")
class StrategyGoalController(private val strategyGoalService: StrategyGoalService) {

    @GetMapping
    fun find(@PathVariable strategyId: UUID): ResponseEntity<StrategyGoalResponse> =
        ResponseEntity.ok(strategyGoalService.find(strategyId))

    @PutMapping
    fun save(
        @PathVariable strategyId: UUID,
        @Valid @RequestBody request: StrategyGoalRequest,
    ): ResponseEntity<GoalResponse> =
        ResponseEntity.ok(strategyGoalService.save(strategyId, request))

    @DeleteMapping
    fun delete(@PathVariable strategyId: UUID): ResponseEntity<Void> {
        strategyGoalService.delete(strategyId)
        return ResponseEntity.noContent().build()
    }
}
