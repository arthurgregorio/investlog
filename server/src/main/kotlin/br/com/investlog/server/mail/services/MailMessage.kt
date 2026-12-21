package br.com.investlog.server.mail.services

import br.com.investlog.server.profile.rest.payloads.AccentColor

data class MailMessage(
    val to: List<String>,
    val subject: String,
    val templateName: String,
    val variables: Map<String, Any?> = emptyMap(),
    val accentColor: AccentColor = AccentColor.BLUE,
) {

    // Spring logs published events through toString(), and the variables can carry a password recovery link
    override fun toString(): String = "MailMessage(to=$to, subject=$subject, templateName=$templateName)"
}
