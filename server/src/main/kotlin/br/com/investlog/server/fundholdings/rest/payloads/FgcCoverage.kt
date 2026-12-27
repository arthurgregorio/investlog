package br.com.investlog.server.fundholdings.rest.payloads

import br.com.investlog.server.jooq.finances.enums.FgcCoverage as StoredFgcCoverage

enum class FgcCoverage(val stored: StoredFgcCoverage) {
    COVERED(StoredFgcCoverage.COVERED),
    NOT_COVERED(StoredFgcCoverage.NOT_COVERED),
    TREASURY(StoredFgcCoverage.TREASURY);

    companion object {
        fun of(stored: StoredFgcCoverage?): FgcCoverage? = entries.find { coverage -> coverage.stored == stored }
    }
}
