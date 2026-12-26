package br.com.investlog.server.config

import org.springframework.boot.context.properties.bind.Binder
import org.springframework.boot.env.YamlPropertySourceLoader
import org.springframework.core.env.MapPropertySource
import org.springframework.core.env.PropertySource
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource
import org.springframework.core.io.ClassPathResource
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InvestlogConfigurationsTest {

    @Test
    fun `falls back to the class defaults when a setting is missing`() {
        val configurations = bind(
            MapPropertySource(
                "minimum",
                mapOf(
                    "investlog.security.totp.lockout-max-attempts" to "5",
                    "investlog.security.totp.lockout-base-duration" to "60s",
                    "investlog.security.login.lockout-max-attempts" to "5",
                    "investlog.security.login.lockout-base-duration" to "60s",
                    "investlog.security.trusted-device.expiry" to "30d",
                    "investlog.google-auth.client-id" to "",
                    "investlog.google-auth.client-secret" to "",
                    "investlog.google-auth.client-base-url" to "",
                    "investlog.br-api.base-url" to "",
                    "investlog.br-api.token" to "",
                    "investlog.coin-gecko.base-url" to "",
                    "investlog.coin-gecko.api-key" to "",
                    "investlog.coin-gecko.api-key-header" to "",
                    "investlog.awesome-api.base-url" to "",
                ),
            ),
        )

        assertFalse(configurations.demoMode.enabled)
        assertTrue(configurations.security.totp.enabled)
        assertFalse(configurations.googleAuth.enabled)
        assertEquals("admin", configurations.security.adminDefaultPassword)
    }

    @Test
    fun `keeps the documented defaults when no environment variable is set`() {
        val configurations = bindApplicationYaml()

        assertFalse(configurations.demoMode.enabled)
        assertTrue(configurations.security.totp.enabled)
        assertEquals("admin", configurations.security.adminDefaultPassword)
        assertEquals(5, configurations.security.totp.lockoutMaxAttempts)
        assertEquals(Duration.ofSeconds(60), configurations.security.totp.lockoutBaseDuration)
        assertEquals(5, configurations.security.login.lockoutMaxAttempts)
        assertEquals(Duration.ofDays(30), configurations.security.trustedDevice.expiry)
        assertEquals(10, configurations.security.recoveryLimit.maxAttempts)
        assertFalse(configurations.googleAuth.enabled)
        assertEquals("", configurations.googleAuth.clientId)
        assertEquals("", configurations.googleAuth.clientSecret)
        assertEquals("http://localhost:8081", configurations.googleAuth.clientBaseUrl)
        assertEquals("", configurations.brApi.token)
        assertEquals("", configurations.coinGecko.apiKey)
        assertEquals("", configurations.mail.encryptionKey)
    }

    @Test
    fun `reads every documented environment variable`() {
        val configurations = bindApplicationYaml(
            environmentVariables = mapOf(
                "TOTP_REQUIRED" to "false",
                "ADMIN_DEFAULT_PASSWORD" to "chosen-password",
                "GOOGLE_AUTH_ENABLED" to "true",
                "GOOGLE_CLIENT_ID" to "client-id",
                "GOOGLE_CLIENT_SECRET" to "client-secret",
                "CLIENT_BASE_URL" to "https://client.test",
                "TOTP_LOCKOUT_MAX_ATTEMPTS" to "7",
                "TOTP_LOCKOUT_BASE_DURATION" to "2m",
                "RECOVERY_LIMIT_MAX_ATTEMPTS" to "3",
                "RECOVERY_LIMIT_BASE_DURATION" to "1m",
                "RECOVERY_LIMIT_FAILURE_WINDOW" to "2h",
                "BRAPI_TOKEN" to "brapi-token",
                "COINGECKO_KEY" to "coingecko-key",
                "MAIL_ENCRYPTION_KEY" to "mail-key",
            ),
        )

        assertFalse(configurations.security.totp.enabled)
        assertEquals("chosen-password", configurations.security.adminDefaultPassword)
        assertTrue(configurations.googleAuth.enabled)
        assertEquals("client-id", configurations.googleAuth.clientId)
        assertEquals("client-secret", configurations.googleAuth.clientSecret)
        assertEquals("https://client.test", configurations.googleAuth.clientBaseUrl)
        assertEquals(7, configurations.security.totp.lockoutMaxAttempts)
        assertEquals(Duration.ofMinutes(2), configurations.security.totp.lockoutBaseDuration)
        assertEquals(3, configurations.security.recoveryLimit.maxAttempts)
        assertEquals(Duration.ofMinutes(1), configurations.security.recoveryLimit.baseDuration)
        assertEquals(Duration.ofHours(2), configurations.security.recoveryLimit.failureWindow)
        assertEquals("brapi-token", configurations.brApi.token)
        assertEquals("coingecko-key", configurations.coinGecko.apiKey)
        assertEquals("mail-key", configurations.mail.encryptionKey)
    }

    @Test
    fun `keeps a client base url that the compose file sets to empty`() {
        val configurations = bindApplicationYaml(environmentVariables = mapOf("CLIENT_BASE_URL" to ""))

        assertEquals("", configurations.googleAuth.clientBaseUrl)
    }

    @Test
    fun `turns demo mode on and totp off under the railway profile`() {
        val configurations = bindApplicationYaml(profile = "railway")

        assertTrue(configurations.demoMode.enabled)
        assertFalse(configurations.security.totp.enabled)
    }

    @Test
    fun `turns totp off under the dev profile`() {
        val configurations = bindApplicationYaml(profile = "dev")

        assertFalse(configurations.security.totp.enabled)
        assertFalse(configurations.demoMode.enabled)
    }

    private fun bindApplicationYaml(
        profile: String? = null,
        environmentVariables: Map<String, Any> = emptyMap(),
    ): InvestlogConfigurations {
        val fileNames = listOfNotNull(profile?.let { "application-$it.yaml" }, "application.yaml")
        val yamlSources = fileNames.flatMap { YamlPropertySourceLoader().load(it, ClassPathResource(it)) }
        val environmentSource = SystemEnvironmentPropertySource(
            StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
            environmentVariables,
        )
        return bind(environmentSource, *yamlSources.toTypedArray())
    }

    private fun bind(vararg sources: PropertySource<*>): InvestlogConfigurations {
        val environment = StandardEnvironment()
        environment.propertySources.toList().forEach { environment.propertySources.remove(it.name) }
        sources.forEach(environment.propertySources::addLast)
        return Binder.get(environment).bind("investlog", InvestlogConfigurations::class.java).get()
    }
}
