package br.org.antennalab.transport

import br.org.antennalab.device.api.Transport
import br.org.antennalab.protocol.sark100.Sark100Protocol

/**
 * Decora qualquer Transport e registra comandos e respostas relevantes no Diagnóstico.
 * Linhas de pontos de varredura não são registradas uma a uma (evita excesso de log).
 */
class LoggingTransport(
    private val inner: Transport,
    private val onExchange: (command: String, response: String, durationMs: Long) -> Unit,
) : Transport {

    override val isOpen: Boolean get() = inner.isOpen
    private var lastCommand: String? = null
    private var lastCommandAt: Long = 0

    override fun open(baudRate: Int) = inner.open(baudRate)
    override fun close() = inner.close()

    override fun write(data: ByteArray) {
        val text = String(data, Charsets.US_ASCII).trim()
        if (text.isNotEmpty()) {
            lastCommand = text
            lastCommandAt = System.currentTimeMillis()
        }
        inner.write(data)
    }

    override fun readLine(timeoutMs: Long): String? {
        val line = inner.readLine(timeoutMs)
        if (line != null) logIfRelevant(line)
        return line
    }

    override fun readAvailable(timeoutMs: Long): String {
        val text = inner.readAvailable(timeoutMs)
        val trimmed = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (trimmed.isNotEmpty()) {
            onExchange("(banner)", trimmed.joinToString(" ").take(300), timeoutMs)
        }
        return text
    }

    override fun drain() = inner.drain()

    private fun logIfRelevant(line: String) {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed == Sark100Protocol.PROMPT) return
        val command = lastCommand ?: return
        val isPointLine = trimmed.count { it == ',' } == 3
        val relevant = trimmed == Sark100Protocol.START_MARKER ||
            trimmed == Sark100Protocol.END_MARKER ||
            trimmed == "OK" ||
            trimmed.startsWith("Error", ignoreCase = true) ||
            trimmed.startsWith("Command <", ignoreCase = true) ||
            !isPointLine
        if (!relevant) return
        val duration = System.currentTimeMillis() - lastCommandAt
        onExchange(command, trimmed.take(300), duration)
        // Mantém o comando apenas durante a varredura para registrar Start e End.
        if (!command.startsWith("scan ")) lastCommand = null
    }
}
