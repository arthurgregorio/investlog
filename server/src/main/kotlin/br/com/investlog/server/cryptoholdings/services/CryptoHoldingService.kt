package br.com.investlog.server.cryptoholdings.services

import br.com.investlog.server.cash.services.CashService
import br.com.investlog.server.cryptoholdings.repositories.CryptoHoldingRepository
import br.com.investlog.server.cryptoholdings.repositories.CryptoLotRepository
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingCreateRequest
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingResponse
import br.com.investlog.server.cryptoholdings.rest.payloads.CryptoHoldingUpdateRequest
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.shared.exceptions.FrozenHoldingException
import br.com.investlog.server.shared.exceptions.InvalidLotUpdateException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.stockholdings.rest.payloads.LotCreateRequest
import br.com.investlog.server.stockholdings.rest.payloads.LotResponse
import br.com.investlog.server.stockholdings.rest.payloads.LotUpdateRequest
import br.com.investlog.server.strategies.rest.payloads.HoldingClassRequest
import br.com.investlog.server.strategies.services.StrategyClassService
import br.com.investlog.server.typelists.rest.payloads.HoldingSegmentRequest
import br.com.investlog.server.typelists.services.HoldingTypeService
import br.com.investlog.server.typelists.services.SegmentService
import br.com.investlog.server.wallets.services.WalletService
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class CryptoHoldingService(
    private val walletService: WalletService,
    private val holdingTypeService: HoldingTypeService,
    private val segmentService: SegmentService,
    private val strategyClassService: StrategyClassService,
    private val cashService: CashService,
    private val holdingRepo: CryptoHoldingRepository,
    private val lotRepo: CryptoLotRepository,
) {

    fun findAll(walletExternalId: UUID, pageable: Pageable): PagedModel<CryptoHoldingResponse> {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.findAll(walletId, pageable)
    }

    fun findById(walletExternalId: UUID, holdingExternalId: UUID): CryptoHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.findByExternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de criptomoeda não encontrada: $holdingExternalId")
    }

    @Transactional
    fun create(walletExternalId: UUID, request: CryptoHoldingCreateRequest): CryptoHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId, WalletKind.CRYPTO).also(walletService::lock)
        return cashService.keepingCashCovered(listOf(walletId)) {
            holdingRepo.create(
                walletInternalId = walletId,
                typeInternalId = request.typeId?.let { typeId -> holdingTypeService.resolveId(typeId, WalletKind.CRYPTO) },
                segmentInternalId = request.segmentId?.let(segmentService::resolveId),
                strategyClassInternalId = strategyClassService.resolveId(request.strategyClassId),
                ticker = request.ticker,
                name = request.name ?: request.ticker.uppercase(),
                currentPrice = request.currentPrice,
                lot = request.lot,
            )
        }
    }

    @Transactional
    fun update(
        walletExternalId: UUID,
        holdingExternalId: UUID,
        request: CryptoHoldingUpdateRequest
    ): CryptoHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.update(
            walletInternalId = walletId,
            externalId = holdingExternalId,
            typeInternalId = request.typeId?.let { typeId -> holdingTypeService.resolveId(typeId, WalletKind.CRYPTO) },
            ticker = request.ticker,
            name = request.name,
            currentPrice = request.currentPrice,
            frozen = request.frozen,
        ) ?: throw NotFoundException("Posição de criptomoeda não encontrada: $holdingExternalId")
    }

    @Transactional
    fun updateSegment(
        walletExternalId: UUID,
        holdingExternalId: UUID,
        request: HoldingSegmentRequest,
    ): CryptoHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.updateSegment(
            walletInternalId = walletId,
            externalId = holdingExternalId,
            segmentInternalId = request.segmentId?.let(segmentService::resolveId),
        ) ?: throw NotFoundException("Posição de criptomoeda não encontrada: $holdingExternalId")
    }

    @Transactional
    fun updateClass(
        walletExternalId: UUID,
        holdingExternalId: UUID,
        request: HoldingClassRequest,
    ): CryptoHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        val holdingId = holdingRepo.findInternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de criptomoeda não encontrada: $holdingExternalId")
        strategyClassService.assignHolding(WalletKind.CRYPTO, holdingId, request.strategyClassId)
        return findById(walletExternalId, holdingExternalId)
    }

    @Transactional
    fun delete(walletExternalId: UUID, holdingExternalId: UUID) {
        val walletId = walletService.lockId(walletExternalId)
        val deleted = cashService.keepingCashCovered(listOf(walletId)) {
            holdingRepo.deleteByExternalId(walletId, holdingExternalId)
        }
        if (deleted == 0) {
            throw NotFoundException("Posição de criptomoeda não encontrada: $holdingExternalId")
        }
    }

    @Transactional
    fun addLot(walletExternalId: UUID, holdingExternalId: UUID, request: LotCreateRequest): LotResponse {
        val walletId = walletService.lockId(walletExternalId)
        val holdingId = holdingRepo.findInternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de criptomoeda não encontrada: $holdingExternalId")
        if (holdingRepo.isFrozen(holdingId)) {
            throw FrozenHoldingException("Esta posição está congelada e não aceita novos lotes")
        }
        return cashService.keepingCashCovered(listOf(walletId)) { lotRepo.addLot(holdingId, request) }
    }

    @Transactional
    fun deleteLot(walletExternalId: UUID, holdingExternalId: UUID, lotExternalId: UUID) {
        val walletId = walletService.lockId(walletExternalId)
        val holdingId = holdingRepo.findInternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de criptomoeda não encontrada: $holdingExternalId")
        if (lotRepo.deleteByExternalId(holdingId, lotExternalId) == 0) {
            throw NotFoundException("Lote não encontrado: $lotExternalId")
        }
        requireSoldUnitsKept(holdingId)
    }

    @Transactional
    fun updateLot(
        walletExternalId: UUID,
        holdingExternalId: UUID,
        lotExternalId: UUID,
        request: LotUpdateRequest,
    ): LotResponse {
        val walletId = walletService.lockId(walletExternalId)
        val holdingId = holdingRepo.findInternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de criptomoeda não encontrada: $holdingExternalId")
        val lot = cashService.keepingCashCovered(listOf(walletId)) {
            lotRepo.updateLot(holdingId, lotExternalId, request)
        } ?: throw NotFoundException("Lote não encontrado: $lotExternalId")
        if (request.quantity != null) requireSoldUnitsKept(holdingId)
        return lot
    }

    private fun requireSoldUnitsKept(holdingId: Long) {
        if (lotRepo.sumQuantity(holdingId) < lotRepo.sumExitedQuantity(holdingId)) throw InvalidLotUpdateException()
    }
}
