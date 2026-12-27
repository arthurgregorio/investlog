package br.com.investlog.server.walletmoves.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import java.time.LocalDate

data class AssetKey(val identifier: String, val typeId: Long?, val maturityDate: LocalDate?, val issuer: String?) {

    companion object {
        fun of(
            kind: WalletKind,
            identifier: String,
            typeId: Long? = null,
            maturityDate: LocalDate? = null,
            issuer: String? = null,
        ): AssetKey =
            if (kind == WalletKind.FUNDS) {
                AssetKey(identifier, typeId, maturityDate, issuer)
            } else {
                AssetKey(identifier.uppercase(), null, null, null)
            }
    }
}
