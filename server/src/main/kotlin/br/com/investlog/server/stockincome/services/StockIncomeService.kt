package br.com.investlog.server.stockincome.services

import br.com.investlog.server.cash.services.CashService
import br.com.investlog.server.cash.services.CashShortfall
import br.com.investlog.server.shared.exceptions.CashNotCoveredException
import br.com.investlog.server.shared.exceptions.InvalidIncomeBatchException
import br.com.investlog.server.shared.exceptions.InvalidIncomeException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.stockincome.repositories.StockIncomeRepository
import br.com.investlog.server.stockincome.rest.payloads.IncomeBatchLineRequest
import br.com.investlog.server.stockincome.rest.payloads.IncomeBatchRequest
import br.com.investlog.server.stockincome.rest.payloads.IncomeLineError
import br.com.investlog.server.stockincome.rest.payloads.IncomeRequest
import br.com.investlog.server.wallets.repositories.WalletRepository
import jakarta.validation.Validator
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@Service
@Transactional(readOnly = true)
class StockIncomeService(
    private val stockIncomeRepository: StockIncomeRepository,
    private val cashService: CashService,
    private val walletRepository: WalletRepository,
    private val validator: Validator,
    private val clock: Clock,
) {
    @Transactional
    fun create(userId: Long, walletId: UUID, holdingId: UUID, request: IncomeRequest) {
        walletRepository.lockByExternalId(userId, walletId)
        val internalHoldingId = requireHolding(userId, walletId, holdingId)
        requireNotInTheFuture(request)
        stockIncomeRepository.insert(internalHoldingId, request)
    }

    @Transactional
    fun update(userId: Long, walletId: UUID, holdingId: UUID, incomeId: UUID, request: IncomeRequest) {
        val walletInternalId = lockWallet(userId, walletId)
        val internalIncomeId = requireIncome(userId, walletId, holdingId, incomeId)
        requireNotInTheFuture(request)
        keepingPaymentCashCovered(walletInternalId) { stockIncomeRepository.update(internalIncomeId, request) }
    }

    @Transactional
    fun delete(userId: Long, walletId: UUID, holdingId: UUID, incomeId: UUID) {
        val walletInternalId = lockWallet(userId, walletId)
        val internalIncomeId = requireIncome(userId, walletId, holdingId, incomeId)
        keepingPaymentCashCovered(walletInternalId) { stockIncomeRepository.delete(internalIncomeId) }
    }

    @Transactional
    fun createBatch(userId: Long, request: IncomeBatchRequest) {
        walletRepository.lockAllOfUser(userId)
        val lines = request.payments!!.map { line -> line ?: IncomeBatchLineRequest() }
        val holdingIds = stockIncomeRepository.findHoldingIds(userId, lines.mapNotNull { line -> line.holdingId })

        val lineErrors = lines.mapIndexedNotNull { index, line ->
            val message = if (line.holdingId in holdingIds) problemOf(line.toPayment()) else UNKNOWN_HOLDING
            message?.let { IncomeLineError(index, it) }
        }
        if (lineErrors.isNotEmpty()) throw InvalidIncomeBatchException(lineErrors)

        stockIncomeRepository.insertAll(lines.map { line -> holdingIds.getValue(line.holdingId!!) to line.toPayment() })
    }

    private fun problemOf(payment: IncomeRequest): String? =
        validator.validate(payment)
            .minByOrNull { violation -> REPORTED_ORDER.indexOf(violation.propertyPath.toString()) }
            ?.message
            ?: FUTURE_DATE.takeIf { isInTheFuture(payment.incomeDate!!) }

    private fun requireNotInTheFuture(request: IncomeRequest) {
        if (isInTheFuture(request.incomeDate!!)) throw InvalidIncomeException(FUTURE_DATE)
    }

    private fun isInTheFuture(date: LocalDate): Boolean =
        date.isAfter(LocalDate.now(clock.withZone(TODAY_ZONE)))

    private fun lockWallet(userId: Long, walletId: UUID): Long =
        walletRepository.lockByExternalId(userId, walletId) ?: throw NotFoundException("Investimento não encontrado")

    private fun keepingPaymentCashCovered(walletId: Long, write: () -> Unit) {
        val alreadySpent = { shortfall: CashShortfall ->
            CashNotCoveredException(
                "O caixa deste provento já saiu da carteira em ${shortfall.formattedDate}. " +
                    "Exclua a transferência ou o saque antes de alterar ou remover o provento."
            )
        }

        cashService.keepingCashCovered(listOf(walletId), alreadySpent, write)
    }

    private fun requireHolding(userId: Long, walletId: UUID, holdingId: UUID): Long =
        stockIncomeRepository.findHoldingId(userId, walletId, holdingId)
            ?: throw NotFoundException("Investimento não encontrado")

    private fun requireIncome(userId: Long, walletId: UUID, holdingId: UUID, incomeId: UUID): Long =
        stockIncomeRepository.findIncomeId(requireHolding(userId, walletId, holdingId), incomeId)
            ?: throw NotFoundException("Provento não encontrado")

    companion object {
        private const val FUTURE_DATE = "A data não pode ser futura"
        private const val UNKNOWN_HOLDING = "Este investimento não existe mais"
        private val TODAY_ZONE: ZoneId = ZoneId.of("America/Sao_Paulo")
        private val REPORTED_ORDER = listOf("incomeDate", "type", "grossAmount", "tax", "taxBelowGrossAmount")
    }
}
