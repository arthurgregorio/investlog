package br.com.investlog.server.currencyrates.services

import br.com.investlog.server.currencyrates.repositories.CurrencyRateRepository
import br.com.investlog.server.currencyrates.rest.payloads.BASE_CURRENCY
import br.com.investlog.server.currencyrates.rest.payloads.CurrencyRateResponse
import br.com.investlog.server.currencyrates.rest.payloads.CurrencyCode
import br.com.investlog.server.shared.exceptions.BaseCurrencyRateException
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal

@Service
@Transactional(readOnly = true)
class CurrencyRateService(
    private val currencyRateRepository: CurrencyRateRepository,
) {

    fun findAll(pageable: Pageable): PagedModel<CurrencyRateResponse> = currencyRateRepository.findAll(pageable)

    @Transactional
    fun upsert(currencyCode: CurrencyCode, rate: BigDecimal): CurrencyRateResponse {
        if (currencyCode == BASE_CURRENCY) {
            throw BaseCurrencyRateException("A moeda base não tem taxa de conversão.")
        }
        return currencyRateRepository.upsert(currencyCode.text, rate)
    }
}
