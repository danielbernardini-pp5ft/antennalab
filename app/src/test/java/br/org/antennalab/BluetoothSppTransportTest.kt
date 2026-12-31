package br.org.antennalab

import br.org.antennalab.device.api.TransportException
import br.org.antennalab.device.sark100.Sark100Analyzer
import br.org.antennalab.domain.DeviceInfo
import br.org.antennalab.transport.BluetoothSppTransport
import br.org.antennalab.transport.SppSocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream

/**
 * Testes do transporte Bluetooth SPP com um socket falso (pipes em memória).
 * Eles validam o transporte e o protocolo PC Link sobre ele; NÃO usam hardware
 * Bluetooth real nem comprovam o Bluetooth do MINI60S.
 */
class BluetoothSppTransportTest {

    private class FakeSppSocket : SppSocket {
        private val clientIn = PipedInputStream(4096)
        private val serverOut = PipedOutputStream(clientIn)
        private val serverIn = PipedInputStream(4096)
        private val clientOut = PipedOutputStream(serverIn)

        var connectFailure: Exception? = null
        var connectDelayMs: Long = 0

        override fun connect() {
            if (connectDelayMs > 0) Thread.sleep(connectDelayMs)
            connectFailure?.let { throw it }
        }

        override fun close() {
            try {
                clientIn.close()
            } catch (_: Exception) {
            }
            try {
                clientOut.close()
            } catch (_: Exception) {
            }
        }

        override val input: InputStream get() = clientIn
        override val output: OutputStream get() = clientOut

        fun send(text: String) {
            serverOut.write(text.toByteArray(Charsets.US_ASCII))
            serverOut.flush()
        }

        fun closeServerSide() {
            try {
                serverOut.close()
            } catch (_: Exception) {
            }
        }

        fun readLine(): String {
            val builder = StringBuilder()
            while (true) {
                val value = serverIn.read()
                if (value < 0) break
                if (value == '\n'.code) break
                if (value != '\r'.code) builder.append(value.toChar())
            }
            return builder.toString()
        }
    }

    @Test
    fun identifyOverBluetoothSendsImpAndReadsBannerAndPoint() {
        val socket = FakeSppSocket()
        val commands = ArrayList<String>()
        Thread {
            try {
                socket.send("SARK SWR Analyzer V05\r\n>>\r\n")
                val command = socket.readLine()
                commands.add(command)
                if (command == "imp") socket.send("1.20,50,0,50\r\n>>\r\n")
            } catch (_: Exception) {
            }
        }.apply { isDaemon = true }.start()
        val transport = BluetoothSppTransport({ listOf(socket) }, connectTimeoutMs = 1_000)
        val analyzer = Sark100Analyzer(
            transport = transport,
            identifyTimeoutMs = 600,
            commandTimeoutMs = 1_500,
            pointTimeoutMs = 1_500,
            simulated = false,
            extraDeviceInfo = DeviceInfo(model = "MINI60S/SARK100 (PC Link)"),
        )
        try {
            val info = analyzer.identify()
            assertTrue(info.identified)
            assertTrue(info.banner, info.banner.contains("SARK SWR Analyzer V05"))
            assertEquals(listOf("imp"), commands)
        } finally {
            analyzer.close()
        }
    }

    @Test
    fun identifyIgnoresBluetoothModuleConnectedNoise() {
        val socket = FakeSppSocket()
        val commands = ArrayList<String>()
        Thread {
            try {
                // O Bluetooth integrado do MINI60S avisa o analisador "+CONNECTED" quando o celular conecta;
                // o analisador responde "Command <+CONNECTED> not found".
                val first = socket.readLine()
                commands.add(first)
                socket.send(">> Command <+CONNECTED> not found >>\r\n>>\r\n")
                val second = socket.readLine()
                commands.add(second)
                if (second == "imp") socket.send("1.20,50,0,50\r\n>>\r\n")
            } catch (_: Exception) {
            }
        }.apply { isDaemon = true }.start()
        val transport = BluetoothSppTransport({ listOf(socket) }, connectTimeoutMs = 1_000)
        val analyzer = Sark100Analyzer(
            transport = transport,
            identifyTimeoutMs = 300,
            commandTimeoutMs = 2_000,
            pointTimeoutMs = 1_500,
            simulated = false,
            extraDeviceInfo = DeviceInfo(model = "MINI60S/SARK100 (PC Link)"),
        )
        try {
            val info = analyzer.identify()
            assertTrue(info.identified)
            assertFalse(info.banner.contains("CONNECTED"))
            assertEquals(listOf("imp", "imp"), commands)
        } finally {
            analyzer.close()
        }
    }

    @Test
    fun readLineReassemblesFragmentsAndEmitsPromptWithoutNewline() {
        val socket = FakeSppSocket()
        val transport = BluetoothSppTransport({ listOf(socket) }, connectTimeoutMs = 1_000)
        try {
            transport.open(57_600)
            socket.send("1.4")
            Thread.sleep(40)
            socket.send(",50,0,50\r\n>>")
            assertEquals("1.4,50,0,50", transport.readLine(1_000))
            assertEquals(">>", transport.readLine(1_000))
        } finally {
            transport.close()
        }
    }

    @Test
    fun readLineReturnsNullOnTimeoutAndThrowsWhenPeerCloses() {
        val socket = FakeSppSocket()
        val transport = BluetoothSppTransport({ listOf(socket) }, connectTimeoutMs = 1_000)
        try {
            transport.open(57_600)
            assertNull(transport.readLine(150))
            socket.closeServerSide()
            try {
                transport.readLine(2_000)
                throw AssertionError("Deveria falhar quando o outro lado fecha a conexão.")
            } catch (exc: TransportException) {
                assertTrue(exc.message.orEmpty(), exc.message.orEmpty().contains("Bluetooth", ignoreCase = true))
            }
        } finally {
            transport.close()
        }
    }

    @Test
    fun connectFailureAndTimeoutAreReported() {
        val failing = FakeSppSocket().apply { connectFailure = IOException("recusado") }
        val transport = BluetoothSppTransport({ listOf(failing) }, connectTimeoutMs = 1_000)
        try {
            transport.open(57_600)
            throw AssertionError("Deveria falhar quando o socket recusa a conexão.")
        } catch (exc: TransportException) {
            assertTrue(exc.message.orEmpty().contains("Bluetooth"))
            assertTrue(exc.message.orEmpty().contains("recusado"))
        }
        val slow = FakeSppSocket().apply { connectDelayMs = 5_000 }
        val timeout = BluetoothSppTransport({ listOf(slow) }, connectTimeoutMs = 100)
        try {
            timeout.open(57_600)
            throw AssertionError("Deveria falhar por tempo esgotado.")
        } catch (exc: TransportException) {
            assertTrue(exc.message.orEmpty().contains("Tempo esgotado ao conectar o Bluetooth"))
        }
    }

    @Test
    fun connectErrorsAreTranslatedToPlainLanguage() {
        val closed = FakeSppSocket().apply {
            connectFailure = IOException("read failed, socket might closed or timeout, read ret: -1")
        }
        try {
            BluetoothSppTransport({ listOf(closed) }, connectTimeoutMs = 1_000).open(57_600)
            throw AssertionError("Deveria falhar com read failed.")
        } catch (exc: TransportException) {
            val message = exc.message.orEmpty()
            assertTrue(message, message.contains("recusou ou fechou a conexão SPP"))
            assertTrue(message, message.contains("Bluetooth do MINI60S"))
            assertTrue(message, message.contains("(detalhe: read failed"))
        }
        val denied = FakeSppSocket().apply {
            connectFailure = SecurityException(
                "UID 10037 / PID 1 lacks permission android.permission.BLUETOOTH",
            )
        }
        try {
            BluetoothSppTransport({ listOf(denied) }, connectTimeoutMs = 1_000).open(57_600)
            throw AssertionError("Deveria falhar com falta de permissão.")
        } catch (exc: TransportException) {
            val message = exc.message.orEmpty()
            assertTrue(message, message.contains("bloqueou o Bluetooth"))
            assertTrue(message, message.contains("lacks permission"))
        }
    }

    @Test
    fun connectFallsBackToNextSocketMethod() {
        val first = FakeSppSocket().apply {
            connectFailure = IOException("read failed, socket might closed or timeout, read ret: -1")
        }
        val second = FakeSppSocket()
        val transport = BluetoothSppTransport({ listOf(first, second) }, connectTimeoutMs = 2_000)
        try {
            transport.open(57_600)
            assertTrue(transport.isOpen)
        } finally {
            transport.close()
        }
    }

    @Test
    fun emptySocketListIsReported() {
        val transport = BluetoothSppTransport({ emptyList() }, connectTimeoutMs = 1_000)
        try {
            transport.open(57_600)
            throw AssertionError("Deveria falhar sem métodos de socket.")
        } catch (exc: TransportException) {
            assertTrue(exc.message.orEmpty().contains("dispositivo pareado"))
        }
    }
}
