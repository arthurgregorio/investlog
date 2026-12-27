package br.com.investlog.server.notifications

import com.zaxxer.hikari.HikariDataSource
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import javax.sql.DataSource
import kotlin.concurrent.thread

class ProbingSmtpServer(dataSource: DataSource) : AutoCloseable {

    private val serverSocket = ServerSocket(0)
    private val pool = dataSource.unwrap(HikariDataSource::class.java).hikariPoolMXBean

    val activeConnectionsPerConnection = CopyOnWriteArrayList<Int>()

    val port: Int = serverSocket.localPort

    init {
        thread(isDaemon = true) {
            while (!serverSocket.isClosed) {
                runCatching {
                    serverSocket.accept().use { activeConnectionsPerConnection.add(pool.activeConnections) }
                }
            }
        }
    }

    override fun close() = serverSocket.close()
}
