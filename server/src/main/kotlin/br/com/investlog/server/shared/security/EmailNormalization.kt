package br.com.investlog.server.shared.security

fun String.normalizedEmail(): String = trim().lowercase()
