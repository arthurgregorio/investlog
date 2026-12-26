package br.com.investlog.server.cryptopricesync.repositories

import java.math.BigDecimal

data class CryptoPriceUpdate(
    val target: CryptoQuoteTarget,
    val price: BigDecimal,
)
