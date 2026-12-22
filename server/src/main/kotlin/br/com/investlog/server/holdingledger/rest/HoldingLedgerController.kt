package br.com.investlog.server.holdingledger.rest

import br.com.investlog.server.holdingledger.repositories.HoldingLedgerRepository
import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryResponse
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.results.repositories.ResultRepository
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.shared.security.CurrentUserProvider
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/wallets/{walletId}")
class HoldingLedgerController(
    private val currentUserProvider: CurrentUserProvider,
    private val resultRepository: ResultRepository,
    private val holdingLedgerRepository: HoldingLedgerRepository,
) {

    @GetMapping("/stock-holdings/{holdingId}/ledger")
    fun findStockLedger(
        @PathVariable walletId: UUID,
        @PathVariable holdingId: UUID,
        pageable: Pageable,
    ): ResponseEntity<Slice<HoldingLedgerEntryResponse>> =
        ResponseEntity.ok(findLedger(walletId, holdingId, WalletKind.STOCKS, pageable))

    @GetMapping("/crypto-holdings/{holdingId}/ledger")
    fun findCryptoLedger(
        @PathVariable walletId: UUID,
        @PathVariable holdingId: UUID,
        pageable: Pageable,
    ): ResponseEntity<Slice<HoldingLedgerEntryResponse>> =
        ResponseEntity.ok(findLedger(walletId, holdingId, WalletKind.CRYPTO, pageable))

    @GetMapping("/fund-holdings/{holdingId}/ledger")
    fun findFundLedger(
        @PathVariable walletId: UUID,
        @PathVariable holdingId: UUID,
        pageable: Pageable,
    ): ResponseEntity<Slice<HoldingLedgerEntryResponse>> =
        ResponseEntity.ok(findLedger(walletId, holdingId, WalletKind.FUNDS, pageable))

    private fun findLedger(
        walletId: UUID,
        holdingId: UUID,
        kind: WalletKind,
        pageable: Pageable,
    ): Slice<HoldingLedgerEntryResponse> {
        val userId = currentUserProvider.getCurrentUser().id
        val position = resultRepository.findPosition(userId, walletId, holdingId)
            ?.takeIf { position -> position.kind == kind }
            ?: throw NotFoundException("Investimento não encontrado")

        return holdingLedgerRepository.findByHolding(kind, position.holdingId, pageable)
    }
}
