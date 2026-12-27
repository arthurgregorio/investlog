package br.com.investlog.server.stockpricesync.repositories

import java.math.BigDecimal

data class StockQuoteTarget(
    val holdingId: Long,
    val ticker: String,
    val previousPrice: BigDecimal?,
)
