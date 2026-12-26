package br.com.investlog.server.auth.security

import br.com.investlog.server.shared.security.normalizedEmail

object AttemptKeys {

    private const val SEPARATOR = "|"

    fun of(email: String, clientIp: String) = "${email.normalizedEmail()}$SEPARATOR$clientIp"

    fun prefixOf(email: String) = "${email.normalizedEmail()}$SEPARATOR"
}
