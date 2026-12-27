package br.com.investlog.server.fundholdings.rest.payloads

import br.com.investlog.server.jooq.finances.enums.FundLiquidity as StoredFundLiquidity

enum class FundLiquidity(val stored: StoredFundLiquidity) {
    DAILY(StoredFundLiquidity.DAILY),
    AT_MATURITY(StoredFundLiquidity.AT_MATURITY);

    companion object {
        fun of(stored: StoredFundLiquidity?): FundLiquidity? = entries.find { liquidity -> liquidity.stored == stored }
    }
}
