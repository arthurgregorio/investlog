package br.com.investlog.server.notifications

import org.jooq.DSLContext
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class ProbingSmtpServer(private val dsl: DSLContext) : AutoCloseable {

    private val serverSocket = ServerSocket(0)

    val openTransactionsPerConnection = CopyOnWriteArrayList<Int>()

    val port: Int = serverSocket.localPort

    init {
        thread(isDaemon = true) {
            while (!serverSocket.isClosed) {
                runCatching {
                    serverSocket.accept().use { openTransactionsPerConnection.add(dsl.openTransactions()) }
                }
            }
        }
    }

    override fun close() = serverSocket.close()
}

fun DSLContext.openTransactions(): Int =
    fetchSingle(
        "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND state LIKE 'idle in transaction%'",
    ).get(0, Int::class.java)
