package br.com.investlog.server.auth.rest.payloads

data class AuthConfigResponse(
    val googleAuthEnabled: Boolean,
    val demoModeEnabled: Boolean,
    val passwordRecoveryEnabled: Boolean,
)
