package br.com.investlog.server.notifications.repositories

import br.com.investlog.server.profile.rest.payloads.AccentColor

data class NotificationRecipient(
    val id: Long,
    val name: String,
    val email: String,
    val preferredCurrency: String,
    val accentColor: AccentColor,
    val preferences: NotificationPreferences,
)
