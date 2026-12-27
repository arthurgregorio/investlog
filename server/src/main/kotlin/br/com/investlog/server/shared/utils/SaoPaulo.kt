package br.com.investlog.server.shared.utils

import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val SAO_PAULO_ZONE_ID = "America/Sao_Paulo"

const val DATE_PATTERN = "dd/MM/yyyy"

val SAO_PAULO: ZoneId = ZoneId.of(SAO_PAULO_ZONE_ID)

val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern(DATE_PATTERN)
