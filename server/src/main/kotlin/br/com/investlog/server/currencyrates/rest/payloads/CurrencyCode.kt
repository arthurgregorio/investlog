package br.com.investlog.server.currencyrates.rest.payloads

import br.com.investlog.server.shared.exceptions.InvalidCurrencyCodeException
import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonValue

enum class CurrencyCode(@JsonValue val text: String) {

    BRL("BRL"),
    USD("USD");

    companion object {
        @JvmStatic
        @JsonCreator
        fun fromText(text: String?): CurrencyCode =
            entries.find { it.text.equals(text, ignoreCase = true) }
                ?: throw InvalidCurrencyCodeException("Código de moeda inválido: use ${entries.joinToString(" ou ") { it.text }}")
    }
}

val BASE_CURRENCY = CurrencyCode.BRL
