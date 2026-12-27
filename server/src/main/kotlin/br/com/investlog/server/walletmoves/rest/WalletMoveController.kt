package br.com.investlog.server.walletmoves.rest

import br.com.investlog.server.shared.security.CurrentUserProvider
import br.com.investlog.server.walletmoves.rest.payloads.WalletMoveRequest
import br.com.investlog.server.walletmoves.services.WalletMoveService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

@RestController
@RequestMapping("/wallets/{walletId}/moves")
class WalletMoveController(
    private val currentUserProvider: CurrentUserProvider,
    private val walletMoveService: WalletMoveService,
) {

    @PostMapping
    fun move(
        @PathVariable walletId: UUID,
        @Valid @RequestBody request: WalletMoveRequest,
    ): ResponseEntity<Void> {

        val userId = currentUserProvider.getCurrentUser().id
        walletMoveService.move(userId, walletId, request)

        return ResponseEntity.status(HttpStatus.CREATED).build()
    }
}
