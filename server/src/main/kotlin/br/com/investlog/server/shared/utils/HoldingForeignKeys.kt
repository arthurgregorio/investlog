package br.com.investlog.server.shared.utils

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.REINVESTMENTS
import br.com.investlog.server.jooq.finances.tables.references.RESULTS

fun resultHoldingColumnOf(kind: WalletKind) = when (kind) {
    WalletKind.STOCKS -> RESULTS.STOCK_HOLDING_ID
    WalletKind.CRYPTO -> RESULTS.CRYPTO_HOLDING_ID
    WalletKind.FUNDS -> RESULTS.FUND_HOLDING_ID
}

fun reinvestmentDestinationColumnOf(kind: WalletKind) = when (kind) {
    WalletKind.STOCKS -> REINVESTMENTS.DESTINATION_STOCK_HOLDING_ID
    WalletKind.CRYPTO -> REINVESTMENTS.DESTINATION_CRYPTO_HOLDING_ID
    WalletKind.FUNDS -> REINVESTMENTS.DESTINATION_FUND_HOLDING_ID
}
