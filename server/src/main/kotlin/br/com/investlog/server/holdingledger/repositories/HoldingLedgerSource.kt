package br.com.investlog.server.holdingledger.repositories

import br.com.investlog.server.jooq.finances.enums.WalletKind
import br.com.investlog.server.jooq.finances.tables.references.CRYPTO_LOTS
import br.com.investlog.server.jooq.finances.tables.references.FUND_CONTRIBUTIONS
import br.com.investlog.server.jooq.finances.tables.references.RESULTS
import br.com.investlog.server.jooq.finances.tables.references.STOCK_LOTS
import org.jooq.Field
import org.jooq.TableField
import org.jooq.impl.DSL
import org.jooq.impl.SQLDataType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

class HoldingLedgerSource(
    val purchaseHoldingId: TableField<*, Long?>,
    val purchaseInternalId: Field<Long?>,
    val purchaseExternalId: Field<UUID?>,
    val purchaseDate: Field<LocalDate?>,
    val purchaseCreatedAt: Field<OffsetDateTime?>,
    val purchaseQuantity: Field<BigDecimal?>,
    val purchaseUnitPrice: Field<BigDecimal?>,
    val purchaseAmount: Field<BigDecimal?>,
    val exitHoldingId: TableField<*, Long?>,
    val takesIncome: Boolean = false,
) {

    companion object {
        fun of(kind: WalletKind): HoldingLedgerSource = when (kind) {
            WalletKind.STOCKS -> HoldingLedgerSource(
                purchaseHoldingId = STOCK_LOTS.STOCK_HOLDING_ID,
                purchaseInternalId = STOCK_LOTS.ID,
                purchaseExternalId = STOCK_LOTS.EXTERNAL_ID,
                purchaseDate = STOCK_LOTS.LOT_DATE,
                purchaseCreatedAt = STOCK_LOTS.CREATED_AT,
                purchaseQuantity = STOCK_LOTS.QUANTITY,
                purchaseUnitPrice = STOCK_LOTS.PRICE,
                purchaseAmount = STOCK_LOTS.QUANTITY.mul(STOCK_LOTS.PRICE),
                exitHoldingId = RESULTS.STOCK_HOLDING_ID,
                takesIncome = true,
            )

            WalletKind.CRYPTO -> HoldingLedgerSource(
                purchaseHoldingId = CRYPTO_LOTS.CRYPTO_HOLDING_ID,
                purchaseInternalId = CRYPTO_LOTS.ID,
                purchaseExternalId = CRYPTO_LOTS.EXTERNAL_ID,
                purchaseDate = CRYPTO_LOTS.LOT_DATE,
                purchaseCreatedAt = CRYPTO_LOTS.CREATED_AT,
                purchaseQuantity = CRYPTO_LOTS.QUANTITY,
                purchaseUnitPrice = CRYPTO_LOTS.PRICE,
                purchaseAmount = CRYPTO_LOTS.QUANTITY.mul(CRYPTO_LOTS.PRICE),
                exitHoldingId = RESULTS.CRYPTO_HOLDING_ID,
            )

            WalletKind.FUNDS -> HoldingLedgerSource(
                purchaseHoldingId = FUND_CONTRIBUTIONS.FUND_HOLDING_ID,
                purchaseInternalId = FUND_CONTRIBUTIONS.ID,
                purchaseExternalId = FUND_CONTRIBUTIONS.EXTERNAL_ID,
                purchaseDate = FUND_CONTRIBUTIONS.CONTRIBUTION_DATE,
                purchaseCreatedAt = FUND_CONTRIBUTIONS.CREATED_AT,
                purchaseQuantity = DSL.castNull(SQLDataType.NUMERIC),
                purchaseUnitPrice = DSL.castNull(SQLDataType.NUMERIC),
                purchaseAmount = FUND_CONTRIBUTIONS.AMOUNT,
                exitHoldingId = RESULTS.FUND_HOLDING_ID,
            )
        }
    }
}
