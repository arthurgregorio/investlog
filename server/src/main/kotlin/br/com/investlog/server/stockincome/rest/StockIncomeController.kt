package br.com.investlog.server.stockincome.rest

import br.com.investlog.server.shared.security.CurrentUserProvider
import br.com.investlog.server.stockincome.rest.payloads.IncomeRequest
import br.com.investlog.server.stockincome.services.StockIncomeService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/wallets/{walletId}/stock-holdings/{holdingId}/income")
class StockIncomeController(
    private val currentUserProvider: CurrentUserProvider,
    private val stockIncomeService: StockIncomeService,
) {
    @PostMapping
    fun create(
        @PathVariable walletId: UUID,
        @PathVariable holdingId: UUID,
        @Valid @RequestBody request: IncomeRequest,
    ): ResponseEntity<Void> {
        val userId = currentUserProvider.getCurrentUser().id
        stockIncomeService.create(userId, walletId, holdingId, request)
        return ResponseEntity.status(HttpStatus.CREATED).build()
    }

    @PutMapping("/{incomeId}")
    fun update(
        @PathVariable walletId: UUID,
        @PathVariable holdingId: UUID,
        @PathVariable incomeId: UUID,
        @Valid @RequestBody request: IncomeRequest,
    ): ResponseEntity<Void> {
        val userId = currentUserProvider.getCurrentUser().id
        stockIncomeService.update(userId, walletId, holdingId, incomeId, request)
        return ResponseEntity.noContent().build()
    }

    @DeleteMapping("/{incomeId}")
    fun delete(
        @PathVariable walletId: UUID,
        @PathVariable holdingId: UUID,
        @PathVariable incomeId: UUID,
    ): ResponseEntity<Void> {
        val userId = currentUserProvider.getCurrentUser().id
        stockIncomeService.delete(userId, walletId, holdingId, incomeId)
        return ResponseEntity.noContent().build()
    }
}
