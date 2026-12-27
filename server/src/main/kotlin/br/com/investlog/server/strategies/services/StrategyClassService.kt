package br.com.investlog.server.strategies.services

import br.com.investlog.server.shared.exceptions.InvalidStrategyException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.shared.security.CurrentUserProvider
import br.com.investlog.server.strategies.repositories.HoldingClassRepository
import br.com.investlog.server.strategies.repositories.StrategyClassRepository
import br.com.investlog.server.strategies.repositories.StrategyClassRow
import br.com.investlog.server.strategies.rest.payloads.ClassAssignmentRequest
import br.com.investlog.server.strategies.rest.payloads.ClassHoldingResponse
import br.com.investlog.server.strategies.rest.payloads.ClassTargetsRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import br.com.investlog.server.jooq.finances.enums.WalletKind as JooqWalletKind

@Service
@Transactional(readOnly = true)
class StrategyClassService(
    private val currentUserProvider: CurrentUserProvider,
    private val strategyClassRepository: StrategyClassRepository,
    private val holdingClassRepository: HoldingClassRepository,
) {

    fun findHoldings(classExternalId: UUID): List<ClassHoldingResponse> {
        val userId = currentUserProvider.getCurrentUser().id
        return holdingClassRepository.findClassHoldings(userId, findClass(classExternalId).id, ClassTargets::effective)
    }

    @Transactional
    fun updateTargets(classExternalId: UUID, request: ClassTargetsRequest): List<ClassHoldingResponse> {
        val strategyClass = findClass(classExternalId)
        if (strategyClass.isDefault) throw InvalidStrategyException("Não definida não tem metas")

        val userId = currentUserProvider.getCurrentUser().id
        val holdings = holdingClassRepository.findActiveTargets(userId, listOf(strategyClass.id))
        val holdingsByReference = holdings.associateBy { holding -> holding.kind to holding.holdingExternalId }
        request.targets.forEach { target ->
            if ((target.kind.jooqWalletKind to target.holdingId) !in holdingsByReference) {
                throw NotFoundException("Investimento não encontrado nesta classe: ${target.holdingId}")
            }
        }

        val requestedTargets = request.targets.associate { target -> (target.kind.jooqWalletKind to target.holdingId) to target.targetPercentage }
        val targets = holdings.map { holding -> requestedTargets[holding.kind to holding.holdingExternalId] }
        ClassTargets.validate(targets)

        holdingClassRepository.setTargets(holdings.zip(targets))
        return holdingClassRepository.findClassHoldings(userId, strategyClass.id, ClassTargets::effective)
    }

    @Transactional
    fun assign(classExternalId: UUID, request: ClassAssignmentRequest) {
        val strategyClass = findClass(classExternalId)
        val userId = currentUserProvider.getCurrentUser().id
        val requested = request.holdings.map { holding -> holding.kind.jooqWalletKind to holding.id }
        val holdingIds = holdingClassRepository.findInternalIds(userId, requested)
        requested.firstOrNull { reference -> reference !in holdingIds }?.let { (_, externalId) ->
            throw NotFoundException("Investimento não encontrado: $externalId")
        }

        requested.groupBy({ (kind, _) -> kind }, { reference -> holdingIds.getValue(reference) })
            .forEach { (kind, ids) -> holdingClassRepository.assign(kind, ids, strategyClass.id) }
    }

    @Transactional
    fun changeHoldingClass(
        kind: JooqWalletKind,
        holdingId: Long,
        currentClassExternalId: UUID,
        requestedClassExternalId: UUID?,
    ) {
        val requestedClassId = resolveId(requestedClassExternalId)
            ?: strategyClassRepository.findDefaultClassId(currentUserProvider.getCurrentUser().id)
        if (requestedClassId != findClass(currentClassExternalId).id) {
            holdingClassRepository.assign(kind, listOf(holdingId), requestedClassId)
        }
    }

    fun resolveId(classExternalId: UUID?): Long? = classExternalId?.let { externalId -> findClass(externalId).id }

    private fun findClass(classExternalId: UUID): StrategyClassRow {
        val userId = currentUserProvider.getCurrentUser().id
        return strategyClassRepository.findByExternalId(userId, classExternalId)
            ?: throw NotFoundException("Classe não encontrada: $classExternalId")
    }
}
