package br.org.antennalab

import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

data class TinyRequest(val requestLine: String, val headers: Map<String, String>, val body: String)

data class TinyResponse(val status: Int, val body: String)

/** Servidor HTTP mínimo para testar o uploader de diagnóstico sem dependências externas. */
class TinyHttpServer(private val handler: (TinyRequest) -> TinyResponse) : AutoCloseable {
    val requests = CopyOnWriteArrayList<TinyRequest>()
    private val socket = ServerSocket(0, 16, InetAddress.getLoopbackAddress())
    val port: Int get() = socket.localPort
    @Volatile
    private var running = true

    init {
        thread(isDaemon = true, name = "tiny-http") {
            while (running) {
                val client = try {
                    socket.accept()
                } catch (_: Exception) {
                    break
                }
                client.use { c ->
                    try {
                        val input = BufferedInputStream(c.getInputStream())
                        val requestLine = readLine(input)
                        val headers = LinkedHashMap<String, String>()
                        while (true) {
                            val line = readLine(input)
                            if (line.isEmpty()) break
                            val idx = line.indexOf(':')
                            if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                        }
                        val length = headers["content-length"]?.toIntOrNull() ?: 0
                        val bodyBytes = ByteArray(length)
                        var read = 0
                        while (read < length) {
                            val n = input.read(bodyBytes, read, length - read)
                            if (n <= 0) break
                            read += n
                        }
                        val request = TinyRequest(requestLine, headers, String(bodyBytes, 0, read, Charsets.UTF_8))
                        requests.add(request)
                        val response = handler(request)
                        val body = response.body.toByteArray(Charsets.UTF_8)
                        val out = c.getOutputStream()
                        val head = "HTTP/1.1 ${response.status} OK\r\n" +
                            "Content-Type: application/json; charset=utf-8\r\n" +
                            "Content-Length: ${body.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        out.write(head.toByteArray(Charsets.US_ASCII))
                        out.write(body)
                        out.flush()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    private fun readLine(input: BufferedInputStream): String {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) break
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
        }
        return sb.toString()
    }

    override fun close() {
        running = false
        try {
            socket.close()
        } catch (_: Exception) {
        }
    }
}
