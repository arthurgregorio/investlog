package br.com.investlog.server.holdingdetails

import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.util.UUID

private val DETAIL_FIELDS = listOf(
    "name",
    "typeId",
    "segmentId",
    "strategyClassId",
    "maturityDate",
    "administrationFeeRate",
    "performanceFeeRate",
    "issuer",
    "liquidity",
    "fgcCoverage",
)

fun RestTestClient.updateDetails(
    walletId: UUID,
    kind: String,
    holdingId: UUID,
    vararg changes: Pair<String, Any?>,
): RestTestClient.ResponseSpec {
    val holding = get()
        .uri("/private/v1/wallets/$walletId/$kind-holdings/$holdingId")
        .exchange()
        .expectStatus().isOk()
        .returnResult<Map<String, Any?>>()
        .responseBody!!
    return putDetails(walletId, kind, holdingId, DETAIL_FIELDS.associateWith { field -> holding[field] } + changes)
}

fun RestTestClient.putDetails(
    walletId: UUID,
    kind: String,
    holdingId: UUID,
    body: Any,
): RestTestClient.ResponseSpec =
    put()
        .uri("/private/v1/wallets/$walletId/$kind-holdings/$holdingId/details")
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .exchange()
