package br.com.investlog.server.notifications.services

data class MaturityAlertLine(
    val badge: String,
    val title: String,
    val subtitle: String,
    val currentValue: String,
    val maturityDate: String,
    val daysToMaturity: String,
    val maturesToday: Boolean,
)
