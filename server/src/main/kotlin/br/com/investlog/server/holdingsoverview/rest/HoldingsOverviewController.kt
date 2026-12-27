package br.com.investlog.server.holdingsoverview.rest

import br.com.investlog.server.holdingsoverview.repositories.HoldingsOverviewRepository
import br.com.investlog.server.holdingsoverview.rest.payloads.HoldingRowResponse
import br.com.investlog.server.shared.security.CurrentUserProvider
import br.com.investlog.server.wallets.rest.payloads.WalletKind
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.context.request.WebRequest
import java.util.UUID

@RestController
@RequestMapping("/holdings")
class HoldingsOverviewController(
    private val currentUserProvider: CurrentUserProvider,
    private val holdingsOverviewRepository: HoldingsOverviewRepository
) {

    @GetMapping
    fun findAll(
        @RequestParam(required = false) kind: WalletKind?,
        webRequest: WebRequest,
        @RequestParam(required = false) walletId: List<UUID>?,
        @RequestParam(required = false) search: String?,
        @RequestParam(required = false, defaultValue = "false") hideFrozen: Boolean,
        pageable: Pageable,
    ): ResponseEntity<PagedModel<HoldingRowResponse>> {

        val userId = currentUserProvider.getCurrentUser().id

        val holdings = holdingsOverviewRepository.findAll(
            userId, kind?.jooqWalletKind, webRequest.typeLabels(), walletId, search, hideFrozen, pageable
        )

        return ResponseEntity.ok(holdings)
    }

    @GetMapping("/report")
    fun findAllForReport(
        @RequestParam(required = false) kind: WalletKind?,
        webRequest: WebRequest,
        @RequestParam(required = false) walletId: List<UUID>?,
        @RequestParam(required = false) search: String?,
        @RequestParam(required = false, defaultValue = "false") hideFrozen: Boolean,
    ): ResponseEntity<List<HoldingRowResponse>> {

        val userId = currentUserProvider.getCurrentUser().id

        val holdings = holdingsOverviewRepository.findAllForReport(
            userId, kind?.jooqWalletKind, webRequest.typeLabels(), walletId, search, hideFrozen
        )

        return ResponseEntity.ok(holdings)
    }

    @GetMapping("/issuers")
    fun findIssuers(): ResponseEntity<List<String>> =
        ResponseEntity.ok(holdingsOverviewRepository.findIssuers(currentUserProvider.getCurrentUser().id))

    // Binding a lone value to List<String> splits it on commas, and a type label is free text that may contain one.
    private fun WebRequest.typeLabels(): List<String>? = getParameterValues("typeLabel")?.toList()
}
