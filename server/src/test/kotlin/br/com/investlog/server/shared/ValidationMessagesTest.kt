package br.com.investlog.server.shared

import br.com.investlog.server.BaseIntegrationTest
import br.com.investlog.server.expectErrors
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import java.util.UUID

class ValidationMessagesTest : BaseIntegrationTest() {

    private val id = UUID.randomUUID()
    private val otherId = UUID.randomUUID()
    private val longName = "a".repeat(61)

    private data class InvalidRequest(
        val method: HttpMethod,
        val uri: String,
        val body: String,
        val errors: List<String>,
    )

    private val newLot = """{"lotDate":"2026-01-10","quantity":0,"price":-1}"""
    private val lotErrors = listOf("A quantidade deve ser maior que zero", "O preço unitário não pode ser negativo")
    private val tickerErrors = listOf("O ticker é obrigatório", "ticker deve conter apenas letras e números")
    private val currentPriceError = "O preço atual não pode ser negativo"
    private val currentValueError = "O valor atual não pode ser negativo"
    private val contributionError = "O valor do aporte deve ser maior que zero"
    private val fundNameError = "O nome do fundo é obrigatório"
    private val feeErrors = listOf("A taxa de administração não pode ser negativa", "A taxa de performance não pode ser negativa")
    private val targetError = "A meta deve estar entre 0 e 100"
    private val walletNameError = "O nome da carteira é obrigatório"

    private val invalidRequests = listOf(
        InvalidRequest(
            HttpMethod.POST,
            "/private/v1/wallets/$id/stock-holdings",
            """{"typeId":"$otherId","ticker":"","currentPrice":-1,"lot":$newLot}""",
            tickerErrors + currentPriceError + lotErrors,
        ),
        InvalidRequest(
            HttpMethod.POST,
            "/private/v1/wallets/$id/crypto-holdings",
            """{"ticker":"","name":null,"currentPrice":-1,"lot":$newLot}""",
            tickerErrors + currentPriceError + lotErrors,
        ),
        InvalidRequest(HttpMethod.PATCH, "/private/v1/wallets/$id/stock-holdings/$otherId", """{"currentPrice":-1}""", listOf(currentPriceError)),
        InvalidRequest(HttpMethod.PATCH, "/private/v1/wallets/$id/crypto-holdings/$otherId", """{"currentPrice":-1}""", listOf(currentPriceError)),
        InvalidRequest(HttpMethod.PATCH, "/private/v1/wallets/$id/stock-holdings/$otherId/lots/$id", newLot, lotErrors),
        InvalidRequest(HttpMethod.PATCH, "/private/v1/wallets/$id/crypto-holdings/$otherId/lots/$id", newLot, lotErrors),
        InvalidRequest(
            HttpMethod.POST,
            "/private/v1/wallets/$id/fund-holdings",
            """{"typeId":"$otherId","name":" ","currentValue":-1,"administrationFeeRate":-1,"performanceFeeRate":-1,"contribution":{"contributionDate":"2026-01-10","amount":0}}""",
            feeErrors + fundNameError + currentValueError + contributionError,
        ),
        InvalidRequest(
            HttpMethod.PUT,
            "/private/v1/wallets/$id/fund-holdings/$otherId/details",
            """{"name":" ","typeId":"$otherId","administrationFeeRate":-1,"performanceFeeRate":-1}""",
            feeErrors + fundNameError,
        ),
        InvalidRequest(HttpMethod.PATCH, "/private/v1/wallets/$id/fund-holdings/$otherId", """{"currentValue":-1}""", listOf(currentValueError)),
        InvalidRequest(
            HttpMethod.PATCH,
            "/private/v1/wallets/$id/fund-holdings/$otherId/contributions/$id",
            """{"contributionDate":"2026-01-10","amount":0}""",
            listOf(contributionError),
        ),
        InvalidRequest(HttpMethod.POST, "/private/v1/strategies", """{"name":" "}""", listOf("O nome da estratégia é obrigatório")),
        InvalidRequest(
            HttpMethod.POST,
            "/private/v1/strategies",
            """{"name":"$longName"}""",
            listOf("O nome da estratégia deve ter no máximo 60 caracteres"),
        ),
        InvalidRequest(
            HttpMethod.PUT,
            "/private/v1/strategies/$id/classes",
            """{"classes":[{"name":" ","targetPercentage":101},{"name":"$longName","targetPercentage":-1}]}""",
            listOf("O nome da classe é obrigatório", "O nome da classe deve ter no máximo 60 caracteres", targetError, targetError),
        ),
        InvalidRequest(
            HttpMethod.PUT,
            "/private/v1/strategy-classes/$id/targets",
            """{"targets":[{"kind":"STOCKS","holdingId":"$id","targetPercentage":101},{"kind":"STOCKS","holdingId":"$otherId","targetPercentage":-1}]}""",
            listOf(targetError, targetError),
        ),
        InvalidRequest(
            HttpMethod.POST,
            "/private/v1/strategy-classes/$id/holdings",
            """{"holdings":[]}""",
            listOf("Selecione ao menos um investimento"),
        ),
        InvalidRequest(HttpMethod.POST, "/private/v1/wallets", """{"name":" ","kind":"STOCKS","currency":"BRL"}""", listOf(walletNameError)),
        InvalidRequest(HttpMethod.PATCH, "/private/v1/wallets/$id", """{"name":" "}""", listOf(walletNameError)),
    )

    @ParameterizedTest
    @ValueSource(strings = ["pt-BR", "en-US", "fr-FR"])
    fun `answers the same Portuguese messages whatever language the browser asks for`(language: String) {
        invalidRequests.forEach { request ->
            apiClient.method(request.method)
                .uri(request.uri)
                .header(HttpHeaders.ACCEPT_LANGUAGE, language)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request.body)
                .exchange()
                .expectStatus().isBadRequest()
                .expectErrors(*request.errors.toTypedArray())
        }
    }
}
