package br.com.investlog.server.ipcasync.services

import br.com.investlog.server.ipcasync.repositories.IpcaRepository
import br.com.investlog.server.shared.http.bcb.SgsSeriesClient
import br.com.investlog.server.shared.http.bcb.SgsSeriesEntry
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.client.HttpClientErrorException
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val logger = KotlinLogging.logger {}

@Service
@Transactional(readOnly = true)
class IpcaSyncService(
    private val ipcaRepository: IpcaRepository,
    private val sgsSeriesClient: SgsSeriesClient,
    private val transactionTemplate: TransactionTemplate,
    private val clock: Clock,
) {

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun syncSeries() {
        val today = LocalDate.now(clock.withZone(SAO_PAULO))
        val currentMonth = YearMonth.from(today)
        val latestMonth = transactionTemplate.execute { ipcaRepository.findLatestMonth() }

        if (latestMonth != null && latestMonth >= currentMonth.minusMonths(1)) {
            logger.info { "IPCA sync skipped: the series is already stored up to $latestMonth" }
            return
        }

        val firstMissingMonth = latestMonth?.plusMonths(1) ?: currentMonth.minusMonths(FIRST_LOAD_MONTHS)
        val entries = fetchSeries(firstMissingMonth.atDay(1), today)

        ipcaRepository.upsert(entries.associate { entry -> YearMonth.from(entry.date) to entry.value })

        logger.info { "IPCA sync completed: ${entries.size} month(s) stored" }
    }

    private fun fetchSeries(from: LocalDate, to: LocalDate): List<SgsSeriesEntry> =
        try {
            sgsSeriesClient.getSeries(IPCA_SERIES, from.format(REQUEST_DATE), to.format(REQUEST_DATE))
        } catch (_: HttpClientErrorException.NotFound) {
            emptyList()
        }

    companion object {
        private const val IPCA_SERIES = 433
        private const val FIRST_LOAD_MONTHS = 60L
        private val SAO_PAULO: ZoneId = ZoneId.of("America/Sao_Paulo")
        private val REQUEST_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    }
}
