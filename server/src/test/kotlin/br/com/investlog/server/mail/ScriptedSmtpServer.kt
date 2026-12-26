package br.com.investlog.server.mail

import java.io.BufferedReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

class ScriptedSmtpServer(private val replyToBody: String?) : AutoCloseable {

    private val serverSocket = ServerSocket(0)

    val receivedBodies = CopyOnWriteArrayList<String>()

    val port: Int = serverSocket.localPort

    init {
        thread(isDaemon = true) {
            while (!serverSocket.isClosed) {
                runCatching { serverSocket.accept().use(::converse) }
            }
        }
    }

    override fun close() = serverSocket.close()

    private fun converse(socket: Socket) {
        val reader = socket.getInputStream().bufferedReader()
        val output = socket.getOutputStream()
        output.reply("220 scripted")

        while (true) {
            val command = reader.readLine() ?: return
            when {
                command.startsWith("DATA") -> {
                    output.reply("354 go ahead")
                    receivedBodies.add(reader.readBody())
                    output.reply(replyToBody ?: return)
                }

                command.startsWith("QUIT") -> return output.reply("221 bye")

                else -> output.reply("250 ok")
            }
        }
    }

    private fun BufferedReader.readBody(): String = generateSequence(::readLine).takeWhile { it != "." }.joinToString("\n")

    private fun OutputStream.reply(line: String) {
        write("$line\r\n".toByteArray())
        flush()
    }
}
