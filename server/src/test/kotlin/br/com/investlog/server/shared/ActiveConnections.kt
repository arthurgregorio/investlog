package br.com.investlog.server.shared

import com.zaxxer.hikari.HikariDataSource
import javax.sql.DataSource

fun DataSource.activeConnections(): Int = unwrap(HikariDataSource::class.java).hikariPoolMXBean.activeConnections
