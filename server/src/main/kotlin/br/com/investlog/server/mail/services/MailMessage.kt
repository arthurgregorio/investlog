package br.com.investlog.server.mail.services

import br.com.investlog.server.profile.rest.payloads.AccentColor

data class MailMessage(
    val to: List<String>,
    val subject: String,
    val templateName: String,
    val variables: Map<String, Any?> = emptyMap(),
    val accentColor: AccentColor = AccentColor.BLUE,
)
