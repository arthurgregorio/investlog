package br.com.investlog.server.config

import java.time.Duration

fun testConfigurations(demoModeEnabled: Boolean = false, clientBaseUrl: String = "") = InvestlogConfigurations(
    demoMode = InvestlogConfigurations.DemoMode(enabled = demoModeEnabled),
    security = InvestlogConfigurations.Security(
        totp = InvestlogConfigurations.Security.Totp(
            lockoutMaxAttempts = 5,
            lockoutBaseDuration = Duration.ofMinutes(1),
        ),
        login = InvestlogConfigurations.Security.Login(
            lockoutMaxAttempts = 5,
            lockoutBaseDuration = Duration.ofMinutes(1),
        ),
        trustedDevice = InvestlogConfigurations.Security.TrustedDevice(expiry = Duration.ofDays(30)),
    ),
    googleAuth = InvestlogConfigurations.GoogleAuth(clientId = "", clientSecret = "", clientBaseUrl = clientBaseUrl),
    brApi = InvestlogConfigurations.BrApi(baseUrl = "", token = ""),
    coinGecko = InvestlogConfigurations.CoinGecko(baseUrl = "", apiKey = "", apiKeyHeader = ""),
    awesomeApi = InvestlogConfigurations.AwesomeApi(baseUrl = ""),
)
