package br.com.investlog.server.strategygoals.rest.payloads

import java.time.YearMonth

data class IpcaStatusResponse(val syncEnabled: Boolean, val lastMonth: YearMonth?)
