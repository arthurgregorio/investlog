package br.com.investlog.server.stockincome.rest

import br.com.investlog.server.shared.security.CurrentUserProvider
import br.com.investlog.server.stockincome.repositories.StockIncomeRepository
import br.com.investlog.server.stockincome.rest.payloads.IncomeBatchRequest
import br.com.investlog.server.stockincome.rest.payloads.IncomeHoldingResponse
import br.com.investlog.server.stockincome.rest.payloads.IncomeResponse
import br.com.investlog.server.stockincome.services.StockIncomeService
import jakarta.validation.Valid
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/income")
class IncomeController(
    private val currentUserProvider: CurrentUserProvider,
    private val stockIncomeService: StockIncomeService,
    private val stockIncomeRepository: StockIncomeRepository,
) {
    @PostMapping
    fun createBatch(@Valid @RequestBody request: IncomeBatchRequest): ResponseEntity<Void> {
        val userId = currentUserProvider.getCurrentUser().id
        stockIncomeService.createBatch(userId, request)
        return ResponseEntity.status(HttpStatus.CREATED).build()
    }

    @GetMapping
    fun findAll(pageable: Pageable): ResponseEntity<PagedModel<IncomeResponse>> {
        val userId = currentUserProvider.getCurrentUser().id
        return ResponseEntity.ok(stockIncomeRepository.findAll(userId, pageable))
    }

    @GetMapping("/holdings")
    fun findHoldings(): ResponseEntity<List<IncomeHoldingResponse>> {
        val userId = currentUserProvider.getCurrentUser().id
        return ResponseEntity.ok(stockIncomeRepository.findHoldings(userId))
    }
}
