package br.com.investlog.server.walletmoves.services

import br.com.investlog.server.cash.services.CashService
import br.com.investlog.server.cash.services.CashShortfall
import br.com.investlog.server.jooq.finances.enums.HoldingStatus
import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.shared.exceptions.InvalidWalletMoveException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.walletmoves.repositories.HoldingContribution
import br.com.investlog.server.walletmoves.repositories.HoldingLot
import br.com.investlog.server.walletmoves.repositories.MovableHolding
import br.com.investlog.server.walletmoves.repositories.MovableHoldingRepository
import br.com.investlog.server.walletmoves.repositories.MoveWallet
import br.com.investlog.server.walletmoves.repositories.NewHoldingContribution
import br.com.investlog.server.walletmoves.repositories.NewHoldingLot
import br.com.investlog.server.walletmoves.repositories.WalletMoveRecord
import br.com.investlog.server.walletmoves.repositories.WalletMoveRepository
import br.com.investlog.server.walletmoves.rest.payloads.WalletMoveItemRequest
import br.com.investlog.server.walletmoves.rest.payloads.WalletMoveRequest
import br.com.investlog.server.wallets.repositories.WalletRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Service
@Transactional(readOnly = true)
class WalletMoveService(
    private val walletMoveRepository: WalletMoveRepository,
    private val movableHoldingRepository: MovableHoldingRepository,
    private val cashService: CashService,
    private val walletRepository: WalletRepository,
) {

    @Transactional
    fun move(userId: Long, originWalletId: UUID, request: WalletMoveRequest) {
        val destinationWalletId = request.destinationWalletId!!
        val items = request.items!!

        if (originWalletId == destinationWalletId) {
            throw InvalidWalletMoveException("A carteira de destino deve ser diferente da carteira de origem")
        }

        val origin = walletMoveRepository.findWallet(userId, originWalletId)
            ?: throw NotFoundException("Carteira não encontrada")
        val destination = walletMoveRepository.findWallet(userId, destinationWalletId)
            ?: throw NotFoundException("Carteira de destino não encontrada")

        if (origin.kind != destination.kind) {
            throw InvalidWalletMoveException("As carteiras de origem e destino devem ser do mesmo tipo")
        }

        if (origin.currency != destination.currency) {
            throw InvalidWalletMoveException("As carteiras de origem e destino devem ter a mesma moeda")
        }

        if (items.map { item -> item.holdingId }.distinct().size != items.size) {
            throw InvalidWalletMoveException("Um investimento não pode ser listado mais de uma vez")
        }

        walletRepository.lockWallets(listOf(origin.id, destination.id))

        val movedAt = LocalDate.now(MOVE_ZONE)

        val alreadySpent = { shortfall: CashShortfall ->
            InvalidWalletMoveException(
                "O caixa dos resgates e proventos desse investimento já saiu da carteira de origem em " +
                    "${shortfall.formattedDate}. Exclua a transferência ou o saque antes de mover."
            )
        }

        cashService.keepingCashCovered(listOf(destination.id)) {
            cashService.keepingCashCovered(listOf(origin.id), alreadySpent) {
                moveHoldings(origin, destination, items, movedAt)
            }
        }
    }

    private fun moveHoldings(origin: MoveWallet, destination: MoveWallet, items: List<WalletMoveItemRequest>, movedAt: LocalDate) {
        val kind = origin.kind
        val requestedMoves = requestedMoves(origin, items)
        val holdings = requestedMoves.map { move -> move.holding }
        val occupied = movableHoldingRepository.findActiveHoldingsByAsset(destination.id, kind, holdings)

        val (copying, reassigning) = requestedMoves
            .filterNot { move -> move.holding.asset in occupied }
            .distinctBy { move -> move.holding.asset }
            .partition { move -> move.partialQuantity != null }
        val reassignedIds = reassigning.map { move -> move.holding.id }.toSet()

        movableHoldingRepository.reassign(kind, reassignedIds, destination.id)
        val destinations = occupied +
            reassigning.associate { move -> move.holding.asset to move.holding.reference } +
            movableHoldingRepository.createCopies(copying.map { move -> move.holding }, destination.id)

        val absorbed = requestedMoves.filterNot { move -> move.holding.id in reassignedIds }
        absorb(kind, absorbed, absorbed.associate { move -> move.holding.id to destinations.getValue(move.holding.asset).id }, movedAt)

        walletMoveRepository.insertAll(
            origin,
            destination,
            requestedMoves.map { move ->
                WalletMoveRecord(move.holding, destinations.getValue(move.holding.asset), move.partialQuantity)
            },
            movedAt,
        )
    }

    private fun requestedMoves(origin: MoveWallet, items: List<WalletMoveItemRequest>): List<RequestedMove> {
        val holdings = movableHoldingRepository.findHoldings(origin.id, origin.kind, items.map { item -> item.holdingId!! })

        return items.map { item ->
            val holding = holdings[item.holdingId] ?: throw NotFoundException("Investimento não encontrado")
            requestedMove(holding, item.quantity)
        }
    }

    private fun requestedMove(holding: MovableHolding, quantity: BigDecimal?): RequestedMove {
        if (holding.status == HoldingStatus.COMPLETED) {
            throw InvalidWalletMoveException("${holding.name} já foi totalmente resgatado e não pode ser movido")
        }

        if (holding.kind == WalletKind.FUNDS && quantity != null) {
            throw InvalidWalletMoveException("Fundos são movidos por inteiro, sem informar quantidade")
        }

        val remainingQuantity = holding.quantity ?: BigDecimal.ZERO

        if (quantity != null && quantity > remainingQuantity) {
            throw InvalidWalletMoveException(
                "A quantidade movida de ${holding.name} não pode ser maior que a quantidade restante de $remainingQuantity"
            )
        }

        return RequestedMove(holding, quantity?.takeIf { moved -> moved.compareTo(remainingQuantity) != 0 })
    }

    private fun absorb(kind: WalletKind, moves: List<RequestedMove>, targetIds: Map<Long, Long>, movedAt: LocalDate) {
        val (splits, wholes) = moves.partition { move -> move.partialQuantity != null }
        val (withHistory, withoutHistory) = wholes.map { move -> move.holding }.partition { holding -> holding.hasResults }

        movableHoldingRepository.reattachChildren(kind, withoutHistory.associate { holding -> holding.id to targetIds.getValue(holding.id) })

        if (kind == WalletKind.FUNDS) {
            splitContributions(withHistory, targetIds, movedAt)
            movableHoldingRepository.transferFundCurrentValues(withoutHistory + withHistory, targetIds)
        } else {
            splitLots(
                kind,
                splits.map { move -> move.holding to move.partialQuantity!! } +
                    withHistory.map { holding -> holding to holding.quantity!! },
                targetIds,
                movedAt,
            )
        }

        val (withIncome, removable) = withoutHistory.partition { holding -> holding.hasIncome }
        movableHoldingRepository.markCompleted(kind, (withHistory + withIncome).map { holding -> holding.id })
        movableHoldingRepository.delete(kind, removable.map { holding -> holding.id })
    }

    private fun splitLots(
        kind: WalletKind,
        splits: List<Pair<MovableHolding, BigDecimal>>,
        targetIds: Map<Long, Long>,
        movedAt: LocalDate,
    ) {
        val lotsByHolding = movableHoldingRepository.findLots(kind, splits.map { (holding, _) -> holding.id })
        val changedLots = mutableListOf<HoldingLot>()

        val newLots = splits.map { (holding, movedQuantity) ->
            val lots = lotsByHolding[holding.id].orEmpty()
            val movedCost = holding.costBasis.multiply(movedQuantity).divide(holding.quantity!!, SCALE, RoundingMode.HALF_UP)
            changedLots += keptLots(holding, lots, movedQuantity, movedCost)

            NewHoldingLot(
                holdingId = targetIds.getValue(holding.id),
                quantity = movedQuantity,
                price = movedCost.divide(movedQuantity, SCALE, RoundingMode.HALF_UP).normalized(),
            )
        }

        movableHoldingRepository.updateLots(kind, changedLots)
        movableHoldingRepository.insertLots(kind, movedAt, newLots)
    }

    private fun keptLots(
        holding: MovableHolding,
        lots: List<HoldingLot>,
        movedQuantity: BigDecimal,
        movedCost: BigDecimal,
    ): List<HoldingLot> {
        val lotQuantity = lots.sumOf { lot -> lot.quantity }
        val lotCost = lots.sumOf { lot -> lot.quantity.multiply(lot.price) }

        val keptQuantities = distribute(lots.map { lot -> lot.quantity }, lotQuantity.subtract(movedQuantity))
        val keptCostAtOriginalPrices = lots.zip(keptQuantities)
            .sumOf { (lot, keptQuantity) -> keptQuantity.multiply(lot.price) }

        val priceFactor = if (holding.hasResults && keptCostAtOriginalPrices.signum() > 0) {
            lotCost.subtract(movedCost).divide(keptCostAtOriginalPrices, SCALE, RoundingMode.HALF_UP)
        } else {
            BigDecimal.ONE
        }

        return lots.zip(keptQuantities).map { (lot, keptQuantity) ->
            HoldingLot(lot.id, keptQuantity.normalized(), lot.price.multiply(priceFactor).normalized())
        }
    }

    private fun splitContributions(holdings: List<MovableHolding>, targetIds: Map<Long, Long>, movedAt: LocalDate) {
        val contributionsByHolding = movableHoldingRepository.findContributions(holdings.map { holding -> holding.id })
        val keptContributions = mutableListOf<HoldingContribution>()
        val emptiedHoldingIds = mutableListOf<Long>()

        holdings.forEach { holding ->
            val contributions = contributionsByHolding[holding.id].orEmpty()
            val contributedAmount = contributions.sumOf { contribution -> contribution.amount }
            val withdrawnCost = contributedAmount.subtract(holding.costBasis)

            if (withdrawnCost.signum() > 0) {
                val keptAmounts = distribute(contributions.map { contribution -> contribution.amount }, withdrawnCost)
                keptContributions += contributions.zip(keptAmounts).map { (contribution, keptAmount) ->
                    HoldingContribution(contribution.id, keptAmount.normalized())
                }
            } else {
                emptiedHoldingIds += holding.id
            }
        }

        movableHoldingRepository.updateContributionAmounts(keptContributions)
        movableHoldingRepository.deleteContributions(emptiedHoldingIds)
        movableHoldingRepository.insertContributions(
            movedAt,
            holdings.filter { holding -> holding.costBasis.signum() > 0 }
                .map { holding -> NewHoldingContribution(targetIds.getValue(holding.id), holding.costBasis) },
        )
    }

    private fun distribute(parts: List<BigDecimal>, newTotal: BigDecimal): List<BigDecimal> {
        val total = parts.sumOf { part -> part }
        val scaledParts = parts.dropLast(1).map { part ->
            part.multiply(newTotal).divide(total, SCALE, RoundingMode.HALF_UP)
        }
        return scaledParts + newTotal.subtract(scaledParts.sumOf { part -> part })
    }

    private class RequestedMove(val holding: MovableHolding, val partialQuantity: BigDecimal?)

    private fun BigDecimal.normalized(): BigDecimal = stripTrailingZeros().let { value ->
        if (value.scale() < 0) value.setScale(0) else value
    }

    companion object {
        private const val SCALE = 20
        private val MOVE_ZONE: ZoneId = ZoneId.of("America/Sao_Paulo")
    }
}
