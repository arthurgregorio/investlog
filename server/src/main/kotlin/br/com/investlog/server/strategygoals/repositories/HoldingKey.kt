package br.com.investlog.server.strategygoals.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import java.util.UUID

data class HoldingKey(val kind: WalletKind, val externalId: UUID)
