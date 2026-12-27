package br.com.investlog.server.config

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "investlog")
data class InvestlogConfigurations(
    val demoMode: DemoMode = DemoMode(),
    val security: Security,
    val googleAuth: GoogleAuth,
    val brApi: BrApi,
    val coinGecko: CoinGecko,
    val awesomeApi: AwesomeApi,
    val mail: Mail = Mail(),
    val bcb: Bcb = Bcb(),
) {
    data class DemoMode(
        val enabled: Boolean = false,
    )

    data class Security(
        val adminDefaultPassword: String = "admin",
        val totp: Totp,
        val login: Login,
        val trustedDevice: TrustedDevice,
        val ipLockout: IpLockout = IpLockout(),
        val registrationLimit: RegistrationLimit = RegistrationLimit(),
        val recoveryLimit: RecoveryLimit = RecoveryLimit(),
        val clientIp: ClientIp = ClientIp(),
    ) {
        data class Totp(
            val enabled: Boolean = true,
            val lockoutMaxAttempts: Int,
            val lockoutBaseDuration: Duration
        )

        data class Login(
            val lockoutMaxAttempts: Int,
            val lockoutBaseDuration: Duration,
        )

        data class TrustedDevice(
            val expiry: Duration,
        )

        data class IpLockout(
            val maxAttempts: Int = 20,
            val baseDuration: Duration = Duration.ofMinutes(1),
            val failureWindow: Duration = Duration.ofMinutes(15),
        )

        data class RegistrationLimit(
            val maxAttempts: Int = 10,
            val baseDuration: Duration = Duration.ofMinutes(15),
            val failureWindow: Duration = Duration.ofHours(1),
        )

        data class RecoveryLimit(
            val maxAttempts: Int = 10,
            val baseDuration: Duration = Duration.ofMinutes(15),
            val failureWindow: Duration = Duration.ofHours(1),
        )

        data class ClientIp(
            val trustedProxyCount: Int = 0,
        )
    }

    data class GoogleAuth(
        val enabled: Boolean = false,
        val clientId: String,
        val clientSecret: String,
        val clientBaseUrl: String
    )

    data class BrApi(
        val baseUrl: String,
        val token: String,
        val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
        val readTimeout: Duration = DEFAULT_READ_TIMEOUT,
    )

    data class CoinGecko(
        val baseUrl: String,
        val apiKey: String,
        val apiKeyHeader: String,
        val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
        val readTimeout: Duration = DEFAULT_READ_TIMEOUT,
    ) {
        fun containsApiKey(): Boolean = apiKey.isNotBlank()
    }

    data class AwesomeApi(
        val baseUrl: String,
        val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
        val readTimeout: Duration = DEFAULT_READ_TIMEOUT,
    )

    data class Bcb(
        val baseUrl: String = "https://api.bcb.gov.br",
        val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
        val readTimeout: Duration = DEFAULT_READ_TIMEOUT,
    )

    data class Mail(
        val encryptionKey: String = "",
    )

    companion object {
        private val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofSeconds(5)
        private val DEFAULT_READ_TIMEOUT: Duration = Duration.ofSeconds(15)
    }
}
