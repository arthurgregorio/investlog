package br.com.investlog.server

import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

class SharedPostgresConnectionDetails(private val container: PostgreSQLContainer) : JdbcConnectionDetails {

    override fun getJdbcUrl(): String = container.jdbcUrl

    override fun getUsername(): String = container.username

    override fun getPassword(): String = container.password
}

@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    @Bean
    fun sharedPostgresConnectionDetails(): SharedPostgresConnectionDetails =
        SharedPostgresConnectionDetails(sharedContainer)

    companion object {
        const val POSTGRES_IMAGE = "postgres:18-alpine"

        private val sharedContainer: PostgreSQLContainer by lazy {
            PostgreSQLContainer(DockerImageName.parse(POSTGRES_IMAGE))
                .withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=300")
                .apply { start() }
        }
    }
}
