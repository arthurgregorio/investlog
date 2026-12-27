package br.com.investlog.server.profile.rest.payloads

data class ProfileResponse(
    val name: String,
    val email: String,
    val accentColor: AccentColor,
    val preferredCurrency: String,
)
