package br.com.investlog.server.configurations.services

import br.com.investlog.server.configurations.ConfigurationKey
import br.com.investlog.server.configurations.SnapshotRetention
import br.com.investlog.server.configurations.repositories.ConfigurationRepository
import br.com.investlog.server.configurations.rest.payloads.ConfigurationResponse
import br.com.investlog.server.shared.exceptions.InvalidConfigurationValueException
import br.com.investlog.server.shared.exceptions.NotFoundException
import br.com.investlog.server.shared.security.DemoModeGuard
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.annotation.PostConstruct
import org.springframework.data.domain.Pageable
import org.springframework.data.web.PagedModel
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import java.util.concurrent.ConcurrentHashMap

private val logger = KotlinLogging.logger {}

@Service
@Transactional(readOnly = true)
class ConfigurationService(
    private val configurationRepository: ConfigurationRepository,
    private val demoModeGuard: DemoModeGuard,
) {

    private val cache = ConcurrentHashMap<String, String>()

    @PostConstruct
    fun loadCache() {
        configurationRepository.findAll().forEach { cache[it.key] = it.value }
        logger.info { "Loaded ${cache.size} configuration(s) into memory" }
    }

    fun findAll(pageable: Pageable): PagedModel<ConfigurationResponse> = configurationRepository.findAll(pageable)

    fun isEnabled(key: ConfigurationKey): Boolean = cache[key.key].toBoolean()

    fun snapshotRetention(): SnapshotRetention {
        val storedValue = cache[ConfigurationKey.SNAPSHOT_RETENTION.key]

        return SnapshotRetention.entries.find { it.name == storedValue } ?: SnapshotRetention.FOREVER
    }

    @Transactional
    fun update(key: String, value: String): ConfigurationResponse {
        demoModeGuard.assertNotDemoMode()

        val configurationKey = ConfigurationKey.entries.find { it.key == key }
            ?: throw NotFoundException("Configuração $key não encontrada")

        if (value !in configurationKey.acceptedValues) {
            throw InvalidConfigurationValueException("Valor inválido para a configuração $key")
        }

        val response = configurationRepository.update(configurationKey.key, value)
            ?: throw NotFoundException("Configuração $key não encontrada")

        cacheAfterCommit(configurationKey.key, value)

        return response
    }

    private fun cacheAfterCommit(key: String, value: String) {
        TransactionSynchronizationManager.registerSynchronization(object : TransactionSynchronization {
            override fun afterCommit() {
                cache[key] = value
            }
        })
    }
}
