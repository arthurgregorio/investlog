package br.com.investlog.server.fundholdings

import br.com.investlog.server.holdingdetails.putDetails
import br.com.investlog.server.holdingdetails.updateDetails
import br.com.investlog.server.holdingledger.exitsOf
import br.com.investlog.server.holdingledger.contributionsOf
import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.create
import br.com.investlog.server.createWallet
import br.com.investlog.server.exchange
import br.com.investlog.server.expectDetail
import br.com.investlog.server.expectErrors
import br.com.investlog.server.fundHolding
import br.com.investlog.server.postFundHolding
import br.com.investlog.server.postHoldingType
import br.com.investlog.server.postSegment
import br.com.investlog.server.fundholdings.rest.payloads.ContributionResponse
import br.com.investlog.server.fundholdings.rest.payloads.FundHoldingResponse
import br.com.investlog.server.typelists.rest.payloads.TypeResponse
import br.com.investlog.server.wallets.rest.payloads.WalletResponse
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.client.RestTestClient
import org.springframework.test.web.servlet.client.returnResult
import java.math.BigDecimal
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class FundHoldingControllerTest : BaseIntegrationTest() {

    @Autowired
    lateinit var restTestClient: RestTestClient

    lateinit var walletId: UUID
    lateinit var fundTypeId: UUID

    @BeforeAll
    fun setup() {
        walletId = restTestClient.post()
            .uri("/private/v1/wallets")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Funds Wallet","kind":"funds","currency":"BRL"}""")
            .exchange()
            .returnResult<WalletResponse>()
            .responseBody!!
            .id

        fundTypeId = restTestClient.post()
            .uri("/private/v1/holding-types")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"name":"Fundos Imobiliários","kinds":["FUNDS"]}""")
            .exchange()
            .returnResult<TypeResponse>()
            .responseBody!!
            .id
    }

    private fun createHolding(name: String = "Tesouro IPCA+", targetWalletId: UUID = walletId): FundHoldingResponse =
        postFundHolding(targetWalletId, fundTypeId, name, "2024-01-10", "5000.00", "5500.00")

    @Test
    fun `creates a fund holding with initial contribution`() {
        val h = createHolding()
        assertNotNull(h.id)
        assertEquals("Tesouro IPCA+", h.name)
        assertEquals(1, contributionsOf(h.id).size)
        assertEquals("2024-01-10", contributionsOf(h.id)[0].contributionDate.toString())
    }

    @Test
    fun `lists fund holdings`() {
        val listedWalletId = createWallet("Listed Funds Wallet", "funds")
        createHolding("Tesouro IPCA+", listedWalletId)

        restTestClient.get()
            .uri("/private/v1/wallets/$listedWalletId/fund-holdings")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.page.totalElements").isEqualTo(1)
            .jsonPath("$.content[0].name").isEqualTo("Tesouro IPCA+")
            .jsonPath("$.content[0].movementCount").isEqualTo(1)
    }

    @Test
    fun `adds a contribution`() {
        val h = createHolding("CDB XP")
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}/contributions")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2024-04-01","amount":2000.00}""")
            .exchange()
            .expectStatus().isCreated()
            .expectBody()
            .jsonPath("$.amount").isEqualTo(2000.00)
    }

    @Test
    fun `updates current value`() {
        val h = createHolding("LCI Banco Inter")
        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"currentValue":6200.00}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.currentValue").isEqualTo(6200.00)
    }

    @Test
    fun `deletes a holding`() {
        val h = createHolding("FII KNRI11")
        restTestClient.delete()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}")
            .exchange()
            .expectStatus().isNoContent()

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `deletes a contribution`() {
        val h = createHolding("Debênture Petrobras")
        val contribution = restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}/contributions")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2024-07-01","amount":1000.00}""")
            .exchange()
            .returnResult<ContributionResponse>()
            .responseBody!!

        restTestClient.delete()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}/contributions/${contribution.id}")
            .exchange()
            .expectStatus().isNoContent()

        assertEquals(1, fundHolding(walletId, h.id).movementCount)
    }

    @Test
    fun `returns 404 for unknown wallet`() {
        restTestClient.get()
            .uri("/private/v1/wallets/${UUID.randomUUID()}/fund-holdings")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `updates a contribution's date`() {
        val h = createHolding("Tesouro Selic 2027")
        val contribution = restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}/contributions")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2024-05-01","amount":3000.00}""")
            .exchange()
            .returnResult<ContributionResponse>()
            .responseBody!!

        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}/contributions/${contribution.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2024-05-20"}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.contributionDate").isEqualTo("2024-05-20")
    }

    @Test
    fun `returns 404 when updating an unknown contribution's date`() {
        val h = createHolding("Tesouro Prefixado 2030")
        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${h.id}/contributions/${UUID.randomUUID()}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2024-05-20"}""")
            .exchange()
            .expectStatus().isNotFound()
    }

    @Test
    fun `returns 404 with the holding id when fetching an unknown holding`() {
        val unknownHoldingId = UUID.randomUUID()

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/fund-holdings/$unknownHoldingId")
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Posição de fundo não encontrada: $unknownHoldingId")
    }

    @Test
    fun `returns 404 with the type id when creating a holding with an unknown fund type`() {
        val unknownTypeId = UUID.randomUUID()

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"$unknownTypeId",
                  "name":"Fundo Fantasma",
                  "currentValue":5500.00,
                  "contribution":{"contributionDate":"2024-01-10","amount":5000.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Tipo não encontrado: $unknownTypeId")
    }

    @Test
    fun `returns 404 with the type id when updating a holding to an unknown fund type`() {
        val holding = createHolding("Fundo Tipo Inexistente")
        val unknownTypeId = UUID.randomUUID()

        restTestClient.updateDetails(walletId, "fund", holding.id, "typeId" to unknownTypeId)
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Tipo não encontrado: $unknownTypeId")
    }

    @Test
    fun `returns 404 with the holding id when updating an unknown holding`() {
        val unknownHoldingId = UUID.randomUUID()

        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/fund-holdings/$unknownHoldingId")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"currentValue":6000.00}""")
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Posição de fundo não encontrada: $unknownHoldingId")
    }

    @Test
    fun `returns 404 with the holding id when deleting an unknown holding`() {
        val unknownHoldingId = UUID.randomUUID()

        restTestClient.delete()
            .uri("/private/v1/wallets/$walletId/fund-holdings/$unknownHoldingId")
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Posição de fundo não encontrada: $unknownHoldingId")
    }

    @Test
    fun `returns 404 with the holding id when adding a contribution to an unknown holding`() {
        val unknownHoldingId = UUID.randomUUID()

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/$unknownHoldingId/contributions")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2024-03-10","amount":1000.00}""")
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Posição de fundo não encontrada: $unknownHoldingId")
    }

    @Test
    fun `returns 404 with the holding id when deleting a contribution of an unknown holding`() {
        val unknownHoldingId = UUID.randomUUID()

        restTestClient.delete()
            .uri("/private/v1/wallets/$walletId/fund-holdings/$unknownHoldingId/contributions/${UUID.randomUUID()}")
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Posição de fundo não encontrada: $unknownHoldingId")
    }

    @Test
    fun `returns 404 with the contribution id when deleting an unknown contribution`() {
        val holding = createHolding("Fundo Aporte Inexistente")
        val unknownContributionId = UUID.randomUUID()

        restTestClient.delete()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${holding.id}/contributions/$unknownContributionId")
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Aporte não encontrado: $unknownContributionId")
    }

    @Test
    fun `returns 404 with the holding id when updating the contribution date of an unknown holding`() {
        val unknownHoldingId = UUID.randomUUID()

        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/fund-holdings/$unknownHoldingId/contributions/${UUID.randomUUID()}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2024-05-20"}""")
            .exchange()
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Posição de fundo não encontrada: $unknownHoldingId")
    }

    private fun createHoldingWithRates(administrationFeeRate: String, performanceFeeRate: String): FundHoldingResponse =
        create(
            "/private/v1/wallets/$walletId/fund-holdings",
            """
                {
                  "typeId":"$fundTypeId",
                  "name":"Fundo Multimercado",
                  "currentValue":5500.00,
                  "administrationFeeRate":$administrationFeeRate,
                  "performanceFeeRate":$performanceFeeRate,
                  "contribution":{"contributionDate":"2024-01-10","amount":5000.00}
                }
            """.trimIndent(),
        )

    @Test
    fun `creates a fund holding with both fee rates and returns them on the next get`() {
        val holding = createHoldingWithRates("1.5", "20")

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${holding.id}")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.administrationFeeRate").isEqualTo(1.5)
            .jsonPath("$.performanceFeeRate").isEqualTo(20)
    }

    @Test
    fun `creates a fund holding without fee rates and stores null for both`() {
        val holding = createHolding("Fundo Sem Taxas")
        assertNull(holding.administrationFeeRate)
        assertNull(holding.performanceFeeRate)

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${holding.id}")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.administrationFeeRate").isEmpty()
            .jsonPath("$.performanceFeeRate").isEmpty()
    }

    @Test
    fun `creates a fund holding with only one fee rate`() {
        val holding = restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""
                {
                  "typeId":"$fundTypeId",
                  "name":"Fundo Taxa Unica",
                  "administrationFeeRate":0.75,
                  "contribution":{"contributionDate":"2024-01-10","amount":5000.00}
                }
            """.trimIndent())
            .exchange()
            .expectStatus().isCreated()
            .returnResult<FundHoldingResponse>()
            .responseBody!!

        assertEquals(0.75, holding.administrationFeeRate!!.toDouble())
        assertNull(holding.performanceFeeRate)
    }

    @Test
    fun `lists fee rates on fund holdings`() {
        val holding = createHoldingWithRates("2", "10")

        val listed = restTestClient.get()
            .uri("/private/v1/wallets/$walletId/fund-holdings?size=100")
            .exchange()
            .expectStatus().isOk()
            .returnResult<String>()
            .responseBody!!

        assertTrue(listed.contains(holding.id.toString()))
        assertTrue(listed.contains("\"administrationFeeRate\":2,"))
        assertTrue(listed.contains("\"performanceFeeRate\":10,"))
    }

    @Test
    fun `the details request replaces both fee rates and keeps the current value`() {
        val holding = createHoldingWithRates("1.5", "20")

        restTestClient.updateDetails(walletId, "fund", holding.id, "administrationFeeRate" to 2.25, "performanceFeeRate" to null)
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.administrationFeeRate").isEqualTo(2.25)
            .jsonPath("$.performanceFeeRate").isEmpty()
            .jsonPath("$.name").isEqualTo("Fundo Multimercado")
            .jsonPath("$.typeId").isEqualTo(fundTypeId.toString())
            .jsonPath("$.currentValue").isEqualTo(5500.00)
    }

    @Test
    fun `patching the current value keeps the stored fee rates`() {
        val holding = createHoldingWithRates("1.5", "20")

        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${holding.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"currentValue":6000.00}""")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.currentValue").isEqualTo(6000.00)
            .jsonPath("$.administrationFeeRate").isEqualTo(1.5)
            .jsonPath("$.performanceFeeRate").isEqualTo(20)
    }

    @Test
    fun `sets a fee rate on a fund holding that had none`() {
        val holding = createHolding("Fundo Legado")

        restTestClient.updateDetails(walletId, "fund", holding.id, "administrationFeeRate" to 0)
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.administrationFeeRate").isEqualTo(0)
            .jsonPath("$.performanceFeeRate").isEmpty()
    }

    @Test
    fun `rejects a negative administration fee rate on create`() {
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""
                {
                  "typeId":"$fundTypeId",
                  "name":"Fundo Invalido",
                  "administrationFeeRate":-0.5,
                  "contribution":{"contributionDate":"2024-01-10","amount":5000.00}
                }
            """.trimIndent())
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("A taxa de administração não pode ser negativa")
    }

    @Test
    fun `rejects a negative performance fee rate on create`() {
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""
                {
                  "typeId":"$fundTypeId",
                  "name":"Fundo Invalido",
                  "performanceFeeRate":-1,
                  "contribution":{"contributionDate":"2024-01-10","amount":5000.00}
                }
            """.trimIndent())
            .exchange()
            .expectStatus().isBadRequest()
            .expectErrors("A taxa de performance não pode ser negativa")
    }

    @Test
    fun `rejects a negative fee rate on update`() {
        val holding = createHoldingWithRates("1.5", "20")

        restTestClient.updateDetails(walletId, "fund", holding.id, "administrationFeeRate" to -1)
            .expectStatus().isBadRequest()
            .expectErrors("A taxa de administração não pode ser negativa")

        restTestClient.updateDetails(walletId, "fund", holding.id, "performanceFeeRate" to -1)
            .expectStatus().isBadRequest()
            .expectErrors("A taxa de performance não pode ser negativa")

        restTestClient.get()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${holding.id}")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.administrationFeeRate").isEqualTo(1.5)
            .jsonPath("$.performanceFeeRate").isEqualTo(20)
    }

    @Test
    fun `updates a contribution's amount and date and the holding's invested amount follows`() {
        val holding = createHolding("Fundo EditadoA")
        val firstContribution = contributionsOf(holding.id).single()
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${holding.id}/contributions")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"contributionDate":"2024-02-10","amount":1000.00}""")
            .exchange()
            .expectStatus().isCreated()

        patchContribution(holding.id, firstContribution.id, """{"contributionDate":"2024-01-12","amount":4000.00}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.contributionDate").isEqualTo("2024-01-12")
            .jsonPath("$.amount").isEqualTo(4000.0)

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$walletId&search=EditadoA")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.content.length()").isEqualTo(1)
            .jsonPath("$.content[0].costBasis").isEqualTo(5000.0)
    }

    @Test
    fun `a date-only body or a null amount changes only the contribution's date`() {
        val holding = createHolding("Fundo EditadoB")
        val contribution = contributionsOf(holding.id).single()

        patchContribution(holding.id, contribution.id, """{"contributionDate":"2024-01-20"}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.contributionDate").isEqualTo("2024-01-20")
            .jsonPath("$.amount").isEqualTo(5000.0)

        patchContribution(holding.id, contribution.id, """{"contributionDate":"2024-01-21","amount":null}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.contributionDate").isEqualTo("2024-01-21")
            .jsonPath("$.amount").isEqualTo(5000.0)
    }

    @Test
    fun `rejects a zero or negative contribution amount`() {
        val holding = createHolding("Fundo EditadoC")
        val contribution = contributionsOf(holding.id).single()

        patchContribution(holding.id, contribution.id, """{"contributionDate":"2024-01-10","amount":0}""")
            .expectStatus().isBadRequest()
            .expectErrors("O valor do aporte deve ser maior que zero")

        patchContribution(holding.id, contribution.id, """{"contributionDate":"2024-01-10","amount":-10}""")
            .expectStatus().isBadRequest()
            .expectErrors("O valor do aporte deve ser maior que zero")

        assertEquals(0, contributionsOf(holding.id).single().amount.compareTo(BigDecimal("5000")))
    }

    @Test
    fun `edits a contribution of a frozen holding`() {
        val holding = createHolding("Fundo EditadoD")
        val contribution = contributionsOf(holding.id).single()
        restTestClient.patch()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${holding.id}")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"frozen":true}""")
            .exchange()
            .expectStatus().isOk()

        patchContribution(holding.id, contribution.id, """{"contributionDate":"2024-01-10","amount":4500.00}""")
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.amount").isEqualTo(4500.0)
    }

    @Test
    fun `returns 404 with the contribution id when editing the amount of an unknown contribution`() {
        val holding = createHolding("Fundo EditadoE")
        val unknownContributionId = UUID.randomUUID()

        patchContribution(holding.id, unknownContributionId, """{"contributionDate":"2024-01-10","amount":10.00}""")
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Aporte não encontrado: $unknownContributionId")
    }

    @Test
    fun `editing a contribution keeps the cost basis and profit of an existing redemption`() {
        val holding = createHolding("Fundo EditadoF")
        val contribution = contributionsOf(holding.id).single()
        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings/${holding.id}/withdrawals")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"resultDate":"2024-06-01","amount":1100.00}""")
            .exchange()
            .expectStatus().isCreated()
        val redemptionBefore = exitsOf(holding.id).single()

        patchContribution(holding.id, contribution.id, """{"contributionDate":"2024-01-10","amount":6000.00}""")
            .expectStatus().isOk()

        val redemptionAfter = exitsOf(holding.id).single()
        assertEquals(redemptionBefore.netAmount, redemptionAfter.netAmount)
        assertEquals(redemptionBefore.profit, redemptionAfter.profit)

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$walletId&search=EditadoF")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.content[0].costBasis").isEqualTo(5000.0)
    }

    @Test
    fun `exposes the type name and rejects a type that does not apply to funds with 400`() {
        val holding = createHolding("Fundo Tipado")
        assertEquals(fundTypeId, holding.typeId)
        assertEquals("Fundos Imobiliários", holding.typeName)

        val stockOnly = postHoldingType("Só Ações Fundo", "STOCKS")

        restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"${stockOnly.id}",
                  "name":"Fundo Errado",
                  "contribution":{"contributionDate":"2024-01-10","amount":100.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isBadRequest()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Tipo não se aplica a este tipo de carteira")

        restTestClient.updateDetails(walletId, "fund", holding.id, "typeId" to stockOnly.id)
            .expectStatus().isBadRequest()
            .expectDetail("Tipo não se aplica a este tipo de carteira")

        assertEquals(fundTypeId, findHolding(holding.id).typeId)
    }

    @Test
    fun `creates a fund holding with a segment, then changes and clears it`() {
        val realEstate = postSegment("Imobiliário")
        val credit = postSegment("Crédito")

        val holding = restTestClient.post()
            .uri("/private/v1/wallets/$walletId/fund-holdings")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "typeId":"$fundTypeId",
                  "segmentId":"${realEstate.id}",
                  "name":"Fundo Segmentado",
                  "contribution":{"contributionDate":"2024-01-10","amount":100.00}
                }
                """.trimIndent()
            )
            .exchange()
            .expectStatus().isCreated()
            .returnResult<FundHoldingResponse>()
            .responseBody!!

        assertEquals(realEstate.id, holding.segmentId)
        assertEquals("Imobiliário", holding.segmentName)

        val withCredit = updateSegment(holding.id, credit.id)
            .expectStatus().isOk()
            .returnResult<FundHoldingResponse>()
            .responseBody!!
        assertEquals(credit.id, withCredit.segmentId)
        assertEquals("Crédito", withCredit.segmentName)

        restTestClient.get()
            .uri("/private/v1/holdings?walletId=$walletId&search=Segmentado")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.content[0].segmentLabel").isEqualTo("Crédito")

        updateSegment(holding.id, null).expectStatus().isOk()
        val cleared = findHolding(holding.id)
        assertNull(cleared.segmentId)
        assertNull(cleared.segmentName)
    }

    @Test
    fun `returns 404 when setting an unknown segment or the segment of an unknown holding`() {
        val holding = createHolding("Fundo Sem Segmento")
        val unknownSegmentId = UUID.randomUUID()
        val unknownHoldingId = UUID.randomUUID()

        updateSegment(holding.id, unknownSegmentId)
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Segmento não encontrado: $unknownSegmentId")

        restTestClient.putDetails(walletId, "fund", unknownHoldingId, mapOf("name" to "Fundo", "typeId" to fundTypeId))
            .expectStatus().isNotFound()
            .expectBody()
            .jsonPath("$.detail").isEqualTo("Posição de fundo não encontrada: $unknownHoldingId")
    }

    private fun updateSegment(holdingId: UUID, segmentId: UUID?) =
        restTestClient.updateDetails(walletId, "fund", holdingId, "segmentId" to segmentId)

    private fun patchContribution(holdingId: UUID, contributionId: UUID, body: String) =
        exchange(HttpMethod.PATCH, "/private/v1/wallets/$walletId/fund-holdings/$holdingId/contributions/$contributionId", body)

    private fun findHolding(holdingId: UUID): FundHoldingResponse = fundHolding(walletId, holdingId)


    private fun contributionsOf(holdingId: UUID) = restTestClient.contributionsOf(walletId, holdingId)

    private fun exitsOf(holdingId: UUID) = restTestClient.exitsOf(walletId, "fund", holdingId)
}
