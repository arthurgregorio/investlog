package br.com.investlog.server.cryptopricesync.repositories

import java.math.BigDecimal

data class CryptoQuoteTarget(
    val holdingId: Long,
    val ticker: String,
    val currency: String,
    val previousPrice: BigDecimal?,
)
