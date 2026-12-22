package br.com.investlog.server.notifications.repositories

enum class NotificationDeliveryKind {
    DAILY_REPORT,
    WEEKLY_REPORT,
    BIWEEKLY_REPORT,
    MONTH_END_REPORT,
    FROZEN_ALERT,
    MATURITY_ALERT,
}
