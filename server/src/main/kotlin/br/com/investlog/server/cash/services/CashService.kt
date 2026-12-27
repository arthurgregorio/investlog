package br.com.investlog.server.cash.services

import br.com.investlog.server.wallets.repositories.OwnedWallet
import br.com.investlog.server.cash.repositories.CashReplayEvent
import br.com.investlog.server.cash.repositories.CashRepository
import br.com.investlog.server.cash.repositories.CashSource
import br.com.investlog.server.cash.repositories.CashTransferRow
import br.com.investlog.server.cash.rest.payloads.CashReconciliationResponse
import br.com.investlog.server.cash.rest.payloads.CashSourceResponse
import br.com.investlog.server.cash.rest.payloads.CashSuggestionResponse
import br.com.investlog.server.cash.rest.payloads.CashTransferRequest
import br.com.investlog.server.cash.rest.payloads.CashTransferResponse
import br.com.investlog.server.cash.rest.payloads.CashWithdrawalRequest
import br.com.investlog.server.cash.rest.payloads.CashWithdrawalResponse
import br.com.investlog.server.currencyrates.repositories.CurrencyRateRepository
import br.com.investlog.server.shared.exceptions.CashNotCoveredException
import br.com.investlog.server.shared.exceptions.InvalidCashOperationException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.wallets.repositories.WalletRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import java.util.UUID

@Service
@Transactional(readOnly = true)
class CashService(
    private val cashRepository: CashRepository,
    private val currencyRateRepository: CurrencyRateRepository,
    private val walletRepository: WalletRepository,
) {

    @Transactional
    fun transfer(userId: Long, walletId: UUID, request: CashTransferRequest): CashTransferResponse {
        val origin = requireWallet(userId, walletId)
        val destination = walletRepository.findOwnedWallet(userId, request.destinationWalletId!!)
            ?: throw NotFoundException("Carteira de destino não encontrada")

        if (origin.id == destination.id) {
            throw InvalidCashOperationException("A carteira de destino deve ser diferente da carteira de origem")
        }

        walletRepository.lockWallets(listOf(origin.id, destination.id))

        val replayBefore = cashRepository.replay(origin.id)
        val transfer = cashRepository.insertTransfer(
            originWalletId = origin.id,
            destinationWalletId = destination.id,
            transferDate = request.transferDate!!,
            amount = request.amount!!,
            rate = rateFor(origin, destination, request.rate),
        )

        refuseShortfallOfRecording(origin.id, replayBefore, transfer.externalId)

        return transfer.toResponse(origin.externalId, destination.externalId)
    }

    @Transactional
    fun deleteTransfer(userId: Long, walletId: UUID, transferId: UUID) {
        val wallet = requireWallet(userId, walletId)
        val found = requireTransfer(wallet.id, transferId)
        walletRepository.lockWallets(listOf(found.originWalletId, found.destinationWalletId))
        val transfer = requireTransfer(wallet.id, transferId)
        val alreadySpent = { shortfall: CashShortfall ->
            CashNotCoveredException(
                "Essa transferência já foi usada na carteira de destino: ${messageOf(shortfall).replaceFirstChar { it.lowercase() }}"
            )
        }

        keepingCashCovered(listOf(transfer.destinationWalletId), alreadySpent) {
            cashRepository.deleteTransfer(transfer.id)
        }
    }

    @Transactional
    fun withdrawToBank(userId: Long, walletId: UUID, request: CashWithdrawalRequest): CashWithdrawalResponse {
        val wallet = lockWallet(userId, walletId)
        val replayBefore = cashRepository.replay(wallet.id)
        val withdrawal = cashRepository.insertWithdrawal(
            walletId = wallet.id,
            withdrawalDate = request.withdrawalDate!!,
            amount = request.amount!!,
            bankName = request.bankName?.trim()?.takeIf { name -> name.isNotEmpty() },
        )

        refuseShortfallOfRecording(wallet.id, replayBefore, withdrawal.externalId)

        return CashWithdrawalResponse(
            id = withdrawal.externalId,
            walletId = wallet.externalId,
            withdrawalDate = withdrawal.withdrawalDate,
            amount = withdrawal.amount,
            bankName = withdrawal.bankName,
        )
    }

    @Transactional
    fun deleteBankWithdrawal(userId: Long, walletId: UUID, withdrawalId: UUID) {
        val wallet = lockWallet(userId, walletId)
        val internalId = cashRepository.findWithdrawalId(wallet.id, withdrawalId)
            ?: throw NotFoundException("Saque não encontrado")

        cashRepository.deleteWithdrawal(internalId)
    }

    @Transactional
    fun markReconciled(userId: Long, walletId: UUID) {
        cashRepository.markReconciled(requireWallet(userId, walletId).id)
    }

    fun findReconciliation(userId: Long): List<CashReconciliationResponse> {
        val wallets = cashRepository.findWallets(userId)
        val replays = cashRepository.replayOfWallets(userId)
        val rates = mutableMapOf<String, BigDecimal>()
        val rateOf = { currency: String -> rates.getOrPut(currency) { currencyRateRepository.findRateOrAnchor(currency) } }

        return wallets.filterNot { wallet -> wallet.cashReconciled }.mapNotNull { wallet ->
            val events = replays[wallet.id].orEmpty()
            val cash = events.lastOrNull()?.balance ?: BigDecimal.ZERO

            if (cash.signum() <= 0) return@mapNotNull null

            val lastEmptyIndex = events.indexOfLast { event -> event.balance.signum() <= 0 }
            val sourceIds = events.drop(lastEmptyIndex + 1)
                .filter { event -> event.eventType in SOURCE_EVENT_TYPES }
                .map { event -> event.eventId }
            val sources = cashRepository.findSources(sourceIds)

            CashReconciliationResponse(
                walletId = wallet.externalId,
                walletName = wallet.name,
                kind = wallet.kind.literal,
                currency = wallet.currency,
                cash = cash,
                sources = sources.map { source -> source.toResponse() },
                suggestion = suggestionFor(wallet, cash, sources, wallets, replays, rateOf),
            )
        }
    }

    fun <T> keepingCashCovered(
        walletIds: Collection<Long>,
        refusalFor: (CashShortfall) -> RuntimeException = ::notCovered,
        write: () -> T,
    ): T {
        val replaysBefore = walletIds.associateWith { walletId -> cashRepository.replay(walletId) }
        val written = write()

        replaysBefore.forEach { (walletId, replayBefore) ->
            worsenedShortfall(walletId, replayBefore)?.let { shortfall -> throw refusalFor(shortfall) }
        }

        return written
    }

    fun findTransferRecipients(walletId: Long): List<Long> = cashRepository.findTransferRecipients(walletId)

    fun messageOf(shortfall: CashShortfall): String =
        "Maior que o caixa disponível em ${shortfall.formattedDate} (${moneyOf(shortfall.available, shortfall.currency)})"

    private fun refuseShortfallOfRecording(walletId: Long, replayBefore: List<CashReplayEvent>, recordedEventId: UUID) {
        val shortfall = worsenedShortfall(walletId, replayBefore) ?: return
        val message = if (shortfall.eventId == recordedEventId) {
            messageOf(shortfall)
        } else {
            "Essa saída deixaria sem caixa ${shortfall.operationName} de ${shortfall.formattedDate}. " +
                "Use um valor menor ou uma data posterior."
        }

        throw InvalidCashOperationException(message)
    }

    private fun worsenedShortfall(walletId: Long, replayBefore: List<CashReplayEvent>): CashShortfall? {
        val replayAfter = cashRepository.replay(walletId)
        val deficitsBefore = replayBefore.associate { event -> event.eventId to event.deficit }
        val endsLower = deficitAtTheEndOf(replayAfter) > deficitAtTheEndOf(replayBefore)
        val worsened = replayAfter.firstOrNull { event ->
            event.isOverdrawn && event.deficit > (deficitsBefore[event.eventId] ?: BigDecimal.ZERO)
        } ?: replayAfter.firstOrNull { event -> endsLower && event.isOverdrawn }

        return worsened?.let { event -> shortfallAt(walletId, event) }
    }

    private fun deficitAtTheEndOf(replay: List<CashReplayEvent>): BigDecimal =
        replay.lastOrNull()?.deficit ?: BigDecimal.ZERO

    private fun shortfallAt(walletId: Long, overdrawn: CashReplayEvent): CashShortfall {
        val wallet = cashRepository.findWalletById(walletId)

        return CashShortfall(
            walletName = wallet.name,
            eventId = overdrawn.eventId,
            eventType = overdrawn.eventType,
            date = overdrawn.eventDate,
            available = overdrawn.balanceBefore,
            currency = wallet.currency,
        )
    }

    private fun notCovered(shortfall: CashShortfall) = CashNotCoveredException(
        "Essa operação deixaria o caixa da carteira ${shortfall.walletName} insuficiente em ${shortfall.formattedDate}. " +
            "Exclua antes ${shortfall.operationName} dessa data."
    )

    private fun suggestionFor(
        wallet: OwnedWallet,
        cash: BigDecimal,
        sources: List<CashSource>,
        wallets: List<OwnedWallet>,
        replays: Map<Long, List<CashReplayEvent>>,
        rateOf: (String) -> BigDecimal,
    ): CashSuggestionResponse? {
        val firstSourceDate = sources.minOfOrNull { source -> source.resultDate } ?: return null
        val lastCandidateDate = firstSourceDate.plusDays(SUGGESTION_WINDOW_DAYS)
        val tolerance = cash * SUGGESTION_TOLERANCE

        val best = wallets.filter { candidate -> candidate.id != wallet.id }
            .flatMap { candidate ->
                replays[candidate.id].orEmpty()
                    .filter { event -> (event.newMoney ?: BigDecimal.ZERO).signum() > 0 }
                    .filter { event -> !event.eventDate.isBefore(firstSourceDate) && !event.eventDate.isAfter(lastCandidateDate) }
                    .map { event ->
                        val converted = event.newMoney!! * rateOf(candidate.currency)
                            .divide(rateOf(wallet.currency), RATE_SCALE, RoundingMode.HALF_UP)
                        Triple(candidate, event, (converted - cash).abs())
                    }
            }
            .filter { (_, _, distance) -> distance <= tolerance }
            .minByOrNull { (_, _, distance) -> distance }
            ?: return null

        val (candidate, event) = best
        val purchase = cashRepository.findPurchases(listOf(event.eventId)).getValue(event.eventId)

        return CashSuggestionResponse(
            walletId = candidate.externalId,
            walletName = candidate.name,
            walletCurrency = candidate.currency,
            holdingName = purchase.holdingName,
            ticker = purchase.ticker,
            purchaseDate = purchase.purchaseDate,
            newMoney = event.newMoney!!,
            rate = rateOf(wallet.currency).divide(rateOf(candidate.currency), RATE_SCALE, RoundingMode.HALF_UP)
                .stripTrailingZeros(),
        )
    }

    private fun rateFor(origin: OwnedWallet, destination: OwnedWallet, rate: BigDecimal?): BigDecimal {
        if (origin.currency == destination.currency) {
            if (rate != null && rate.compareTo(BigDecimal.ONE) != 0) {
                throw InvalidCashOperationException("Carteiras na mesma moeda não usam câmbio")
            }
            return BigDecimal.ONE
        }

        return rate ?: throw InvalidCashOperationException(
            "Informe o câmbio de ${origin.currency} para ${destination.currency}"
        )
    }

    private fun requireWallet(userId: Long, walletId: UUID): OwnedWallet =
        walletRepository.findOwnedWallet(userId, walletId) ?: throw NotFoundException("Carteira não encontrada")

    private fun lockWallet(userId: Long, walletId: UUID): OwnedWallet =
        requireWallet(userId, walletId).also { wallet -> walletRepository.lockWallets(listOf(wallet.id)) }

    private fun requireTransfer(walletId: Long, transferId: UUID): CashTransferRow =
        cashRepository.findTransferTouching(walletId, transferId)
            ?: throw NotFoundException("Transferência não encontrada")

    private fun moneyOf(amount: BigDecimal, currency: String): String {
        val format = NumberFormat.getCurrencyInstance(BRAZILIAN_LOCALE)
        format.currency = Currency.getInstance(currency)
        return format.format(amount).replace(' ', ' ')
    }

    private fun CashTransferRow.toResponse(originExternalId: UUID, destinationExternalId: UUID) = CashTransferResponse(
        id = externalId,
        originWalletId = originExternalId,
        destinationWalletId = destinationExternalId,
        transferDate = transferDate,
        amount = amount,
        rate = rate,
    )

    private fun CashSource.toResponse() = CashSourceResponse(
        resultId = resultId,
        date = resultDate,
        holdingName = holdingName,
        ticker = ticker,
        amount = amount,
        type = type,
        incomeType = incomeType,
    )

    companion object {
        private const val RATE_SCALE = 10
        private val SOURCE_EVENT_TYPES = setOf(CashReplayEvent.WITHDRAWAL, CashReplayEvent.INCOME)
        private const val SUGGESTION_WINDOW_DAYS = 30L
        private val SUGGESTION_TOLERANCE = BigDecimal("0.25")
        private val BRAZILIAN_LOCALE: Locale = Locale.of("pt", "BR")
    }
}
