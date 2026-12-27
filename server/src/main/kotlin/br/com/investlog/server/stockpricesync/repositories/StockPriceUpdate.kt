package br.com.investlog.server.stockpricesync.repositories

import java.math.BigDecimal

data class StockPriceUpdate(
    val target: StockQuoteTarget,
    val price: BigDecimal,
)
