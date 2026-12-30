package br.org.antennalab.transport

import br.org.antennalab.device.api.Transport
import br.org.antennalab.device.api.TransportClosedException
import br.org.antennalab.device.api.TransportException
import br.org.antennalab.protocol.sark100.Sark100Protocol
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Socket SPP mínimo. Abstrai o BluetoothSocket do Android para permitir teste em JVM
 * sem hardware nem emulador de Bluetooth.
 */
interface SppSocket {
    /** Abre a conexão RFCOMM com o dispositivo pairado. Pode lançar exceção. */
    fun connect()

    fun close()

    val input: InputStream
    val output: OutputStream
}

/**
 * Transporte Bluetooth SPP (perfil de porta serial, UUID 00001101-...-00805F9B34FB)
 * para o MINI60S/SARK100 com módulo Bluetooth opcional (HC-06/BC04 e similares).
 *
 * O módulo Bluetooth é transparente: entrega os mesmos bytes do UART do aparelho
 * (57600 8N1 configurados no módulo); por isso o protocolo é o mesmo PC Link do cabo
 * USB e o parâmetro baudRate de [open] não é usado aqui.
 *
 * A leitura roda em uma thread dedicada e enfileira linhas completas (terminadas em \n),
 * com suporte a timeout em [readLine]/[readAvailable]. O prompt ">>" do protocolo é
 * reconhecido mesmo quando o aparelho o envia sem quebra de linha.
 */
class BluetoothSppTransport(
    private val openSockets: () -> List<SppSocket>,
    private val connectTimeoutMs: Long = 15_000L,
) : Transport {


    private val queue = LinkedBlockingQueue<String>(QUEUE_CAPACITY)
    private val writeLock = Any()

    @Volatile
    private var socket: SppSocket? = null

    @Volatile
    private var reader: Thread? = null

    @Volatile
    private var readerFinished = false

    @Volatile
    private var readError: String? = null

    @Volatile
    override var isOpen: Boolean = false
        private set

    override fun open(baudRate: Int) {
        if (isOpen) return
        val candidates = try {
            openSockets()
        } catch (exc: TransportException) {
            throw exc
        } catch (exc: Exception) {
            throw TransportException(getString("Falha ao preparar o Bluetooth: ", exc), exc)
        }
        if (candidates.isEmpty()) {
            throw TransportException(
                "Não foi possível preparar a conexão Bluetooth com este dispositivo pareado. " +
                    "Confirme se o módulo está pareado e ligado e tente de novo.",
            )
        }
        val s = connectFirst(candidates)
        socket = s
        readError = null
        readerFinished = false
        queue.clear()
        isOpen = true
        val thread = Thread({ readLoop(s) }, "BluetoothSppTransport-read").apply { isDaemon = true }
        reader = thread
        thread.start()
    }

    /**
     * Tenta cada socket em sequência (SPP seguro, SPP sem autenticação, canal RFCOMM 1)
     * até um conectar. O tempo total é limitado por [connectTimeoutMs].
     */
    private fun connectFirst(candidates: List<SppSocket>): SppSocket {
        val deadline = System.currentTimeMillis() + connectTimeoutMs
        var lastFailure: Throwable? = null
        var lastDetail = ""
        for (candidate in candidates) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) break
            val outcome = tryConnect(candidate, remaining)
            if (outcome == null) return candidate
            lastFailure = outcome.first
            lastDetail = outcome.second
            closeQuietly(candidate)
        }
        if (lastFailure == null || System.currentTimeMillis() >= deadline) {
            throw TransportException(
                "Tempo esgotado ao conectar o Bluetooth ($connectTimeoutMs ms). Verifique se o analisador está " +
                    "ligado, se o módulo Bluetooth está pareado com o Android, se o LCD mostra Waiting Link (PC Link) " +
                    "e se o módulo não está conectado a outro celular ou computador (alguns módulos aceitam só uma " +
                    "conexão por vez).",
            )
        }
        throw TransportException(
            "Não foi possível conectar pelo Bluetooth: ${describeConnectError(lastDetail)}",
            lastFailure,
        )
    }

    /** Retorna null se conectou; caso contrário, (exceção, detalhe) da falha. */
    private fun tryConnect(s: SppSocket, timeoutMs: Long): Pair<Throwable, String>? {
        var failure: Throwable? = null
        val done = CountDownLatch(1)
        val thread = Thread({
            try {
                s.connect()
            } catch (exc: Throwable) {
                failure = exc
            } finally {
                done.countDown()
            }
        }, "BluetoothSppTransport-connect").apply { isDaemon = true }
        thread.start()
        val finished = try {
            done.await(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            false
        }
        if (!finished) return Pair(TransportException("tempo esgotado"), "tempo esgotado")
        val error = failure ?: return null
        val detail = error.message ?: error.javaClass.simpleName
        return Pair(error, detail)
    }

    private fun readLoop(s: SppSocket) {
        val line = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        try {
            val input = s.input
            while (isOpen) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                for (i in 0 until count) {
                    val value = buffer[i].toInt() and 0xFF
                    if (value == '\n'.code) {
                        enqueue(line.toString("US-ASCII").trimEnd('\r'))
                        line.reset()
                    } else {
                        line.write(value)
                    }
                }
                emitPromptIfPresent(line)
            }
            if (isOpen) readError = "O dispositivo Bluetooth encerrou a conexão."
        } catch (exc: Exception) {
            if (isOpen) readError = getString("Falha ao ler do Bluetooth: ", exc)
        } finally {
            readerFinished = true
        }
    }

    /**
     * O firmware do SARK100/MINI60S envia o prompt ">>". Alguns módulos Bluetooth o entregam
     * sem CR/LF; nesse caso ele é emitido como linha assim que aparece no fim do buffer.
     */
    private fun emitPromptIfPresent(line: ByteArrayOutputStream) {
        val text = line.toString("US-ASCII")
        val trimmed = text.trimEnd()
        if (!trimmed.endsWith(Sark100Protocol.PROMPT)) return
        val before = trimmed.removeSuffix(Sark100Protocol.PROMPT).trimEnd()
        if (before.isNotEmpty()) enqueue(before)
        enqueue(Sark100Protocol.PROMPT)
        line.reset()
    }

    private fun enqueue(line: String) {
        if (!queue.offer(line)) {
            queue.poll()
            queue.offer(line)
        }
    }

    private fun closeQuietly(s: SppSocket) {
        try {
            s.close()
        } catch (_: Exception) {
        }
    }

    private fun checkReader() {
        if (queue.isNotEmpty()) return
        if (readerFinished || readError != null) {
            throw TransportException(readError ?: "O dispositivo Bluetooth encerrou a conexão.")
        }
    }

    override fun write(data: ByteArray) {
        synchronized(writeLock) {
            if (!isOpen) throw TransportClosedException("A conexão Bluetooth não está aberta.")
            val current = socket ?: throw TransportClosedException("A conexão Bluetooth não está aberta.")
            try {
                current.output.write(data)
                current.output.flush()
            } catch (exc: Exception) {
                throw TransportException("Falha ao escrever no Bluetooth: ${exc.message ?: exc.javaClass.simpleName}", exc)
            }
        }
    }

    override fun readLine(timeoutMs: Long): String? {
        if (!isOpen) throw TransportClosedException("A conexão Bluetooth não está aberta.")
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) {
                checkReader()
                return null
            }
            val line = queue.poll(remaining.coerceAtMost(POLL_MS), TimeUnit.MILLISECONDS)
            if (line != null) return line
            checkReader()
        }
    }

    override fun readAvailable(timeoutMs: Long): String {
        if (!isOpen) throw TransportClosedException("A conexão Bluetooth não está aberta.")
        val builder = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) break
            val line = queue.poll(remaining.coerceAtMost(POLL_MS), TimeUnit.MILLISECONDS)
            if (line != null) {
                builder.append(line).append("\r\n")
                continue
            }
            if (readerFinished) {
                checkReader()
                break
            }
        }
        return builder.toString()
    }

    override fun drain() {
        if (!isOpen) return
        queue.clear()
    }

    override fun close() {
        isOpen = false
        val current = socket
        socket = null
        queue.clear()
        if (current != null) closeQuietly(current)
        reader?.interrupt()
        reader = null
    }

    /**
     * Traduz o erro do Android/Bluetooth para linguagem simples. O detalhe técnico
     * fica entre parênteses para o relatório de diagnóstico.
     */
    private fun describeConnectError(detail: String): String {
        val text = detail.lowercase()
        val technical = "(detalhe: $detail)"
        return when {
            text.contains("lacks permission") || text.contains("securityexception") ->
                "o Android bloqueou o Bluetooth $technical. Confirme a permissão de dispositivos próximos e " +
                    "use a versão mais recente do aplicativo."
            text.contains("read failed") || text.contains("socket might closed") ||
                text.contains("broken pipe") || text.contains("connection reset") ||
                text.contains("connection refused") || text.contains("recusad") ->
                "o dispositivo pareado recusou ou fechou a conexão SPP $technical. Verifique se ele é o " +
                    "módulo Bluetooth do analisador: fones, relógios e outros dispositivos pareados não " +
                    "respondem ao protocolo do MINI60S/SARK100."
            text.contains("timed out") || text.contains("timeout") ->
                "tempo esgotado ao conectar o dispositivo pareado $technical. Verifique se o módulo está " +
                    "ligado e pareado e se o LCD mostra Waiting Link (PC Link)."
            else ->
                "$detail. Confirme se o módulo está ligado e pareado com o Android; se o pareamento pedia " +
                    "senha, o PIN habitual dos módulos HC-06 é 1234."
        }
    }

    private fun getString(prefix: String, exc: Throwable): String =
        prefix + (exc.message ?: exc.javaClass.simpleName)

    companion object {
        private const val QUEUE_CAPACITY = 256
        private const val POLL_MS = 200L
    }
}
