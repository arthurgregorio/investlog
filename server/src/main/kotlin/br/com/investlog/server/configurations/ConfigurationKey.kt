package br.com.investlog.server.configurations

enum class ConfigurationKey(val key: String) {
    STOCK_PRICE_SYNC_ENABLED("stock_price_sync_enabled"),
    CRYPTO_PRICE_SYNC_ENABLED("crypto_price_sync_enabled"),
    USD_PRICE_SYNC_ENABLED("usd_price_sync_enabled"),
    WALLET_SNAPSHOT_ENABLED("wallet_snapshot_enabled"),
    IPCA_SYNC_ENABLED("ipca_sync_enabled"),
}
