package br.com.investlog.server.holdingledger

import br.com.investlog.server.fundholdings.rest.payloads.ContributionResponse
import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryResponse
import br.com.investlog.server.holdingledger.rest.payloads.HoldingLedgerEntryType
import br.com.investlog.server.stockholdings.rest.payloads.LotResponse
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.util.UUID

data class HoldingLedgerPage(
    val content: List<HoldingLedgerEntryResponse>,
    val number: Int,
    val last: Boolean,
)

fun RestTestClient.ledger(walletId: UUID, kind: String, holdingId: UUID, query: String = "size=100"): HoldingLedgerPage =
    get()
        .uri("/private/v1/wallets/$walletId/$kind-holdings/$holdingId/ledger?$query")
        .exchange()
        .expectStatus().isOk()
        .returnResult<HoldingLedgerPage>()
        .responseBody!!

fun RestTestClient.lotsOf(walletId: UUID, kind: String, holdingId: UUID): List<LotResponse> =
    purchasesOf(walletId, kind, holdingId).map { entry ->
        LotResponse(id = entry.id, lotDate = entry.date, quantity = entry.quantity!!, price = entry.unitPrice!!)
    }

fun RestTestClient.contributionsOf(walletId: UUID, holdingId: UUID): List<ContributionResponse> =
    purchasesOf(walletId, "fund", holdingId).map { entry ->
        ContributionResponse(id = entry.id, contributionDate = entry.date, amount = entry.netAmount)
    }

fun RestTestClient.exitsOf(walletId: UUID, kind: String, holdingId: UUID): List<HoldingLedgerEntryResponse> =
    ledger(walletId, kind, holdingId).content.filter { entry -> entry.type == HoldingLedgerEntryType.WITHDRAWAL || entry.type == HoldingLedgerEntryType.REINVESTMENT }

private fun RestTestClient.purchasesOf(walletId: UUID, kind: String, holdingId: UUID): List<HoldingLedgerEntryResponse> =
    ledger(walletId, kind, holdingId).content
        .filter { entry -> entry.type == HoldingLedgerEntryType.PURCHASE }
        .reversed()
