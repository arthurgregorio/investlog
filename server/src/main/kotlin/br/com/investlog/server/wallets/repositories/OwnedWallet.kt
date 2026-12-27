package br.com.investlog.server.wallets.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.WALLETS
import org.jooq.DSLContext
import org.jooq.Record
import java.util.UUID

data class OwnedWallet(
    val id: Long,
    val externalId: UUID,
    val name: String,
    val kind: WalletKind,
    val currency: String,
    val cashReconciled: Boolean,
)

fun DSLContext.selectOwnedWallets() =
    select(WALLETS.ID, WALLETS.EXTERNAL_ID, WALLETS.NAME, WALLETS.KIND, WALLETS.CURRENCY, WALLETS.CASH_RECONCILED)
        .from(WALLETS)

fun Record.toOwnedWallet() = OwnedWallet(
    id = get(WALLETS.ID)!!,
    externalId = get(WALLETS.EXTERNAL_ID)!!,
    name = get(WALLETS.NAME)!!,
    kind = get(WALLETS.KIND)!!,
    currency = get(WALLETS.CURRENCY)!!,
    cashReconciled = get(WALLETS.CASH_RECONCILED)!!,
)
