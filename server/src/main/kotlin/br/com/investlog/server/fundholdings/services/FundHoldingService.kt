package br.com.investlog.server.fundholdings.services

import br.com.investlog.server.cash.services.CashService
import br.com.investlog.server.fundholdings.repositories.FundContributionRepository
import br.com.investlog.server.fundholdings.repositories.FundHoldingRepository
import br.com.investlog.server.fundholdings.rest.payloads.ContributionCreateRequest
import br.com.investlog.server.fundholdings.rest.payloads.ContributionResponse
import br.com.investlog.server.fundholdings.rest.payloads.ContributionUpdateRequest
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingCreateRequest
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingMaturityDateRequest
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingUpdateRequest
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.shared.exceptions.FrozenHoldingException
import br.com.investlog.server.shared.exceptions.InvalidLotUpdateException
import br.com.investlog.server.shared.exceptions.NotFoundException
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
class FundHoldingService(
    private val walletService: WalletService,
    private val holdingTypeService: HoldingTypeService,
    private val segmentService: SegmentService,
    private val strategyClassService: StrategyClassService,
    private val cashService: CashService,
    private val holdingRepo: FundHoldingRepository,
    private val contributionRepo: FundContributionRepository,
) {

    fun findAll(walletExternalId: UUID, pageable: Pageable): PagedModel<FundHoldingResponse> {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.findAll(walletId, pageable)
    }

    fun findById(walletExternalId: UUID, holdingExternalId: UUID): FundHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.findByExternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
    }

    @Transactional
    fun create(walletExternalId: UUID, request: FundHoldingCreateRequest): FundHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId, WalletKind.FUNDS).also(walletService::lock)
        return cashService.keepingCashCovered(listOf(walletId)) {
            holdingRepo.create(
                walletInternalId = walletId,
                typeInternalId = holdingTypeService.resolveId(request.typeId, WalletKind.FUNDS),
                segmentInternalId = request.segmentId?.let(segmentService::resolveId),
                strategyClassInternalId = strategyClassService.resolveId(request.strategyClassId),
                name = request.name,
                currentValue = request.currentValue,
                administrationFeeRate = request.administrationFeeRate,
                performanceFeeRate = request.performanceFeeRate,
                maturityDate = request.maturityDate,
                contribution = request.contribution,
            )
        }
    }

    @Transactional
    fun update(walletExternalId: UUID, holdingExternalId: UUID, request: FundHoldingUpdateRequest): FundHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.update(
            walletInternalId = walletId,
            externalId = holdingExternalId,
            typeInternalId = request.typeId?.let { typeId -> holdingTypeService.resolveId(typeId, WalletKind.FUNDS) },
            name = request.name,
            currentValue = request.currentValue,
            administrationFeeRate = request.administrationFeeRate,
            performanceFeeRate = request.performanceFeeRate,
            frozen = request.frozen,
        ) ?: throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
    }

    @Transactional
    fun updateSegment(
        walletExternalId: UUID,
        holdingExternalId: UUID,
        request: HoldingSegmentRequest,
    ): FundHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.updateSegment(
            walletInternalId = walletId,
            externalId = holdingExternalId,
            segmentInternalId = request.segmentId?.let(segmentService::resolveId),
        ) ?: throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
    }

    @Transactional
    fun updateMaturityDate(
        walletExternalId: UUID,
        holdingExternalId: UUID,
        request: FundHoldingMaturityDateRequest,
    ): FundHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        return holdingRepo.updateMaturityDate(walletId, holdingExternalId, request.maturityDate)
            ?: throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
    }

    @Transactional
    fun updateClass(
        walletExternalId: UUID,
        holdingExternalId: UUID,
        request: HoldingClassRequest,
    ): FundHoldingResponse {
        val walletId = walletService.resolveId(walletExternalId)
        val holdingId = holdingRepo.findInternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
        strategyClassService.assignHolding(WalletKind.FUNDS, holdingId, request.strategyClassId)
        return findById(walletExternalId, holdingExternalId)
    }

    @Transactional
    fun delete(walletExternalId: UUID, holdingExternalId: UUID) {
        val walletId = walletService.lockId(walletExternalId)
        val deleted = cashService.keepingCashCovered(listOf(walletId)) {
            holdingRepo.deleteByExternalId(walletId, holdingExternalId)
        }
        if (deleted == 0) {
            throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
        }
    }

    @Transactional
    fun addContribution(walletExternalId: UUID, holdingExternalId: UUID, request: ContributionCreateRequest): ContributionResponse {
        val walletId = walletService.lockId(walletExternalId)
        val holdingId = holdingRepo.findInternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
        if (holdingRepo.isFrozen(holdingId)) {
            throw FrozenHoldingException("Esta posição está congelada e não aceita novos aportes")
        }
        return cashService.keepingCashCovered(listOf(walletId)) {
            contributionRepo.addContribution(holdingId, request)
        }
    }

    @Transactional
    fun deleteContribution(walletExternalId: UUID, holdingExternalId: UUID, contributionExternalId: UUID) {
        val walletId = walletService.lockId(walletExternalId)
        val holdingId = holdingRepo.findInternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
        val deleted = keepingWithdrawnCostContributed(holdingId) {
            contributionRepo.deleteByExternalId(holdingId, contributionExternalId)
        }
        if (deleted == 0) {
            throw NotFoundException("Aporte não encontrado: $contributionExternalId")
        }
    }

    @Transactional
    fun updateContribution(
        walletExternalId: UUID,
        holdingExternalId: UUID,
        contributionExternalId: UUID,
        request: ContributionUpdateRequest,
    ): ContributionResponse {
        val walletId = walletService.lockId(walletExternalId)
        val holdingId = holdingRepo.findInternalId(walletId, holdingExternalId)
            ?: throw NotFoundException("Posição de fundo não encontrada: $holdingExternalId")
        return cashService.keepingCashCovered(listOf(walletId)) {
            keepingWithdrawnCostContributed(holdingId) {
                contributionRepo.updateContribution(holdingId, contributionExternalId, request)
            }
        } ?: throw NotFoundException("Aporte não encontrado: $contributionExternalId")
    }

    private fun <T> keepingWithdrawnCostContributed(holdingId: Long, write: () -> T): T {
        val contributedBefore = contributionRepo.sumAmount(holdingId)
        val written = write()
        val contributedAfter = contributionRepo.sumAmount(holdingId)

        if (contributedAfter < contributedBefore && contributedAfter < contributionRepo.sumWithdrawnCost(holdingId)) {
            throw InvalidLotUpdateException(
                "Os aportes não podem ficar abaixo do custo já resgatado do fundo. Desfaça o resgate antes."
            )
        }

        return written
    }
}
