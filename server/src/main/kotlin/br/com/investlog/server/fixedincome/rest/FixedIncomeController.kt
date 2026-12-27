package br.com.investlog.server.fixedincome.rest

import br.com.investlog.server.fixedincome.rest.payloads.FixedIncomeResponse
import br.com.investlog.server.fixedincome.services.FixedIncomeService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/fixed-income")
class FixedIncomeController(private val fixedIncomeService: FixedIncomeService) {

    @GetMapping
    fun find(): ResponseEntity<FixedIncomeResponse> = ResponseEntity.ok(fixedIncomeService.find())
}
