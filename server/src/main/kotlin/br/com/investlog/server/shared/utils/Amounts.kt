package br.com.investlog.server.shared.utils

import java.math.BigDecimal

fun BigDecimal.normalized(): BigDecimal = stripTrailingZeros().let { value ->
    if (value.scale() < 0) value.setScale(0) else value
}
