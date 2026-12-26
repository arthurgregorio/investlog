package br.com.investlog.server.cryptopricesync.services

import br.com.investlog.server.shared.http.coingecko.CoinGeckoClient
import br.com.investlog.server.cryptopricesync.repositories.CryptoPriceSyncRepository
import br.com.investlog.server.cryptopricesync.repositories.CryptoPriceUpdate
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClientException
import java.math.BigDecimal

private val logger = KotlinLogging.logger {}

@Service
@Transactional(readOnly = true)
class CryptoPriceSyncService(
    private val coinGeckoClient: CoinGeckoClient,
    private val coinGeckoSymbolResolver: CoinGeckoSymbolResolver,
    private val cryptoPriceSyncRepository: CryptoPriceSyncRepository,
    private val transactionTemplate: TransactionTemplate,
) {

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun syncPrices(): Boolean {
        val holdings = transactionTemplate.execute { cryptoPriceSyncRepository.findActiveHoldings() }
        val tickers = acceptable(holdings.map { holding -> holding.ticker }.distinct(), TICKER_PATTERN, "ticker")
        val currencies = acceptable(
            holdings.map { holding -> holding.currency }.distinct().sorted(),
            CURRENCY_PATTERN,
            "currency",
        )

        if (tickers.isEmpty() || currencies.isEmpty()) {
            logger.debug { "No crypto holdings to sync" }
            return true
        }

        logger.debug { "Resolving ${tickers.size} ticker(s) to CoinGecko ids" }

        val tickerToCoinId = resolveTickers(tickers.distinct().sorted()) ?: return false

        val unresolved = tickers - tickerToCoinId.keys
        if (unresolved.isNotEmpty()) {
            logger.warn { "No CoinGecko match for ticker(s) ${unresolved.joinToString()}, keeping last-known price" }
        }

        if (tickerToCoinId.isEmpty()) return true

        val coinIdToTicker = tickerToCoinId.entries.associate { (ticker, coinId) -> coinId to ticker }

        val prices = fetchPrices(coinIdToTicker.keys.joinToString(","), currencies) ?: return false

        val updates = holdings.mapNotNull { holding ->
            val coinId = tickerToCoinId[holding.ticker] ?: return@mapNotNull null
            val price = prices[coinId]?.get(holding.currency.lowercase()) ?: return@mapNotNull null
            CryptoPriceUpdate(holding, price)
        }
        val updatedCount = cryptoPriceSyncRepository.updatePrices(updates)

        logger.info { "Crypto price sync completed: $updatedCount holding(s) updated" }
        return true
    }

    private fun acceptable(values: List<String>, pattern: Regex, label: String): List<String> {
        val (accepted, rejected) = values.partition { pattern.matches(it) }
        if (rejected.isNotEmpty()) {
            logger.warn { "Skipping ${rejected.size} malformed $label value(s): ${rejected.joinToString { printable(it) }}" }
        }
        return accepted
    }

    private fun resolveTickers(tickers: List<String>): Map<String, String>? =
        try {
            coinGeckoSymbolResolver.resolve(tickers)
        } catch (ex: RestClientException) {
            val resolvedOneByOne = if (tickers.size > 1 && isRejectedRequest(ex)) {
                logger.warn(ex) { "CoinGecko rejected the ticker batch, resolving ticker by ticker" }
                tickers.mapNotNull { ticker -> resolveSingleTicker(ticker) }
                    .reduceOrNull { resolved, addition -> resolved + addition }
            } else {
                null
            }
            resolvedOneByOne.also { if (it == null) reportFailedRun(ex, "resolve the tickers") }
        }

    private fun resolveSingleTicker(ticker: String): Map<String, String>? =
        try {
            coinGeckoSymbolResolver.resolve(listOf(ticker))
        } catch (ex: RestClientException) {
            logger.warn(ex) { "Failed to resolve ticker ${printable(ticker)} via CoinGecko, skipping it" }
            null
        }

    private fun fetchPrices(ids: String, currencies: List<String>): Map<String, Map<String, BigDecimal>>? =
        try {
            coinGeckoClient.getPrices(ids = ids, vsCurrencies = currencies.joinToString(",") { it.lowercase() })
        } catch (ex: RestClientException) {
            val fetchedOneByOne = if (currencies.size > 1 && isRejectedRequest(ex)) {
                logger.warn(ex) { "CoinGecko rejected the currency batch, fetching prices currency by currency" }
                currencies.mapNotNull { currency -> fetchSingleCurrencyPrices(ids, currency) }.reduceOrNull(::mergePrices)
            } else {
                null
            }
            fetchedOneByOne.also { if (it == null) reportFailedRun(ex, "fetch the prices") }
        }

    private fun fetchSingleCurrencyPrices(ids: String, currency: String): Map<String, Map<String, BigDecimal>>? =
        try {
            coinGeckoClient.getPrices(ids = ids, vsCurrencies = currency.lowercase())
        } catch (ex: RestClientException) {
            logger.warn(ex) { "Failed to fetch ${printable(currency)} prices from CoinGecko, skipping that currency" }
            null
        }

    private fun reportFailedRun(ex: RestClientException, step: String) {
        logger.error(ex) { "Crypto price sync run failed: could not $step via CoinGecko, keeping last-known prices" }
    }

    private fun mergePrices(
        merged: Map<String, Map<String, BigDecimal>>,
        addition: Map<String, Map<String, BigDecimal>>,
    ): Map<String, Map<String, BigDecimal>> =
        (merged.keys + addition.keys).associateWith { coinId ->
            merged[coinId].orEmpty() + addition[coinId].orEmpty()
        }

    private fun isRejectedRequest(ex: RestClientException): Boolean =
        ex is HttpClientErrorException && ex.statusCode.value() in REJECTED_REQUEST_STATUS_CODES

    private fun printable(value: String): String =
        if (value.length > MAXIMUM_LOGGED_LENGTH) value.take(MAXIMUM_LOGGED_LENGTH) + "…" else value

    companion object {
        private val TICKER_PATTERN = Regex("^[A-Za-z0-9]{1,20}$")
        private val CURRENCY_PATTERN = Regex("^[A-Za-z]{3,5}$")
        private val REJECTED_REQUEST_STATUS_CODES = setOf(400, 404, 414, 422)
        private const val MAXIMUM_LOGGED_LENGTH = 40
    }
}
