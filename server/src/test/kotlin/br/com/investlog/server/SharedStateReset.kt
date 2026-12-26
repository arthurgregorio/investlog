package br.com.investlog.server

import br.com.investlog.server.configurations.services.ConfigurationService
import br.com.investlog.server.shared.security.MutableClock
import com.zaxxer.hikari.HikariDataSource
import liquibase.Scope
import liquibase.changelog.ChangeLogHistoryServiceFactory
import liquibase.changelog.FastCheckService
import org.springframework.cache.CacheManager
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import org.springframework.test.util.AopTestUtils
import java.time.Clock
import java.time.Duration
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ConcurrentMap

class SharedStateReset(private val context: ConfigurableApplicationContext) {

    fun reset() {
        awaitAsynchronousTasks()
        val dataSource = context.getBean(HikariDataSource::class.java)
        dataSource.hikariPoolMXBean?.softEvictConnections()
        DatabaseBaseline.restore(dataSource)
        forgetAppliedMigrations()
        clearInMemoryMaps()
        context.beansOfType(CacheManager::class.java).forEach { cacheManager ->
            cacheManager.cacheNames.forEach { cacheManager.getCache(it)?.clear() }
        }
        context.beansOfType(Clock::class.java).filterIsInstance<MutableClock>().forEach(MutableClock::reset)
        context.beansOfType(AdminSessionCookieInterceptor::class.java).forEach(AdminSessionCookieInterceptor::forgetSession)
        context.beansOfType(ConfigurationService::class.java).forEach(ConfigurationService::loadCache)
    }

    private fun forgetAppliedMigrations() {
        Scope.getCurrentScope().getSingleton(ChangeLogHistoryServiceFactory::class.java).resetAll()
        Scope.getCurrentScope().getSingleton(FastCheckService::class.java).clearCache()
    }

    private fun awaitAsynchronousTasks() {
        val executors = context.beansOfType(ThreadPoolTaskExecutor::class.java)
        val deadline = System.nanoTime() + ASYNCHRONOUS_TASK_TIMEOUT.toNanos()
        while (executors.any { it.activeCount > 0 || it.queueSize > 0 }) {
            check(System.nanoTime() < deadline) { "Asynchronous tasks of the previous test class are still running" }
            Thread.sleep(POLLING_INTERVAL.toMillis())
        }
    }

    private fun clearInMemoryMaps() {
        val visited = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        context.beanFactory.singletonNames
            .mapNotNull(context.beanFactory::getSingleton)
            .map { AopTestUtils.getUltimateTargetObject<Any>(it) }
            .forEach { clearMapsOf(it, visited) }
    }

    private fun clearMapsOf(instance: Any, visited: MutableSet<Any>) {
        if (!instance.javaClass.name.startsWith(APPLICATION_PACKAGE) || !visited.add(instance)) return

        generateSequence<Class<*>>(instance.javaClass) { it.superclass }
            .flatMap { it.declaredFields.asSequence() }
            .filterNot { java.lang.reflect.Modifier.isStatic(it.modifiers) }
            .forEach { field ->
                field.isAccessible = true
                when (val value = field.get(instance)) {
                    null -> Unit
                    is ConcurrentMap<*, *> -> value.clear()
                    else -> clearMapsOf(value, visited)
                }
            }
    }

    private fun <T : Any> ConfigurableApplicationContext.beansOfType(type: Class<T>): Collection<T> =
        getBeansOfType(type).values

    companion object {
        private const val APPLICATION_PACKAGE = "br.com.investlog.server."
        private val ASYNCHRONOUS_TASK_TIMEOUT: Duration = Duration.ofSeconds(30)
        private val POLLING_INTERVAL: Duration = Duration.ofMillis(20)
    }
}
