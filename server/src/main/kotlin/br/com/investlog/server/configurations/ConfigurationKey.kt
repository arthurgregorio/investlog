package br.com.investlog.server.configurations

private val TOGGLE_VALUES = setOf("true", "false")

enum class ConfigurationKey(val key: String, val acceptedValues: Set<String>) {
    STOCK_PRICE_SYNC_ENABLED("stock_price_sync_enabled", TOGGLE_VALUES),
    CRYPTO_PRICE_SYNC_ENABLED("crypto_price_sync_enabled", TOGGLE_VALUES),
    USD_PRICE_SYNC_ENABLED("usd_price_sync_enabled", TOGGLE_VALUES),
    WALLET_SNAPSHOT_ENABLED("wallet_snapshot_enabled", TOGGLE_VALUES),
    IPCA_SYNC_ENABLED("ipca_sync_enabled", TOGGLE_VALUES),
    SNAPSHOT_RETENTION("snapshot_retention", SnapshotRetention.entries.map { it.name }.toSet()),
}
