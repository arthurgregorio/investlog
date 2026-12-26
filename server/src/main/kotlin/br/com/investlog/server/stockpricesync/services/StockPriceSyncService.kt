package br.com.investlog.server.stockpricesync.services

import br.com.investlog.server.shared.http.brapi.StocksClient
import br.com.investlog.server.stockpricesync.repositories.StockPriceSyncRepository
import br.com.investlog.server.stockpricesync.repositories.StockPriceUpdate
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.RestClientException
import java.math.BigDecimal

private val logger = KotlinLogging.logger {}

@Service
@Transactional(readOnly = true)
class StockPriceSyncService(
    private val stocksClient: StocksClient,
    private val stockPriceSyncRepository: StockPriceSyncRepository,
    private val transactionTemplate: TransactionTemplate,
) {

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun syncPrices() {
        val holdings = transactionTemplate.execute { stockPriceSyncRepository.findActiveHoldings() }
        val tickers = holdings.map { holding -> holding.ticker }.distinct()

        logger.debug { "Syncing prices for ${tickers.size} tickers" }

        val prices = tickers.mapNotNull { ticker -> fetchPrice(ticker)?.let { price -> ticker to price } }.toMap()
        val updates = holdings.mapNotNull { holding -> prices[holding.ticker]?.let { price -> StockPriceUpdate(holding, price) } }
        val updatedCount = stockPriceSyncRepository.updatePrices(updates)

        logger.info { "Prices for ${tickers.size} tickers synced, $updatedCount holding(s) updated" }
    }

    private fun fetchPrice(ticker: String): BigDecimal? {
        val price = try {
            stocksClient.getQuote(ticker).results.firstOrNull()?.data?.regularMarketPrice
        } catch (ex: RestClientException) {
            logger.error(ex) { "Failed to fetch brapi.dev quote for ticker $ticker, keeping last-known price" }
            null
        }

        if (price == null) {
            logger.warn { "No price returned by brapi.dev for ticker $ticker, keeping last-known price" }
        }

        return price
    }
}
