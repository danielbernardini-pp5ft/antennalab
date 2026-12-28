package br.org.antennalab.transport

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import br.org.antennalab.device.api.Transport
import br.org.antennalab.device.api.TransportClosedException
import br.org.antennalab.device.api.TransportException
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import java.io.ByteArrayOutputStream

/**
 * Transporte USB serial do Android. Usa a biblioteca usb-serial-for-android,
 * que cobre os chips possíveis no MINI60S (FTDI, CH340, CP210x, PL2303, CDC-ACM).
 */
class UsbSerialTransport(
    context: Context,
    private val device: UsbDevice,
    private val chipName: String? = null,
) : Transport {

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private var port: UsbSerialPort? = null
    private var lineBuffer = ByteArrayOutputStream()
    private var pendingVolatile = false

    override var isOpen: Boolean = false
        private set

    val isDetached: Boolean
        get() = pendingVolatile

    override fun open(baudRate: Int) {
        if (isOpen) return
        val driver: UsbSerialDriver = UsbSerialProber.getDefaultProber().probeDevice(device)
            ?: throw TransportException(
                "Dispositivo USB ${hex(device.vendorId)}:${hex(device.productId)} não tem driver " +
                    "serial compatível (FTDI, CH340, CP210x, PL2303 ou CDC-ACM).",
            )
        val connection = usbManager.openDevice(device)
            ?: throw TransportException("Não foi possível abrir o dispositivo USB. Permissão negada ou aparelho desconectado.")
        try {
            val serialPort = driver.ports.firstOrNull()
                ?: throw TransportException("O driver serial não expôs nenhuma porta.")
            serialPort.open(connection)
            try {
                serialPort.setParameters(baudRate, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                try {
                    serialPort.dtr = true
                    serialPort.rts = true
                } catch (_: Exception) {
                }
            } catch (exc: Exception) {
                try {
                    serialPort.close()
                } catch (_: Exception) {
                }
                throw TransportException("Falha ao configurar a porta serial (${exc.message}).")
            }
            port = serialPort
            lineBuffer = ByteArrayOutputStream()
            isOpen = true
            pendingVolatile = false
        } catch (exc: Exception) {
            try {
                connection.close()
            } catch (_: Exception) {
            }
            if (exc is TransportException) throw exc
            throw TransportException("Falha ao abrir a porta serial USB: ${exc.message}")
        }
    }

    override fun close() {
        isOpen = false
        lineBuffer = ByteArrayOutputStream()
        val current = port
        port = null
        if (current != null) {
            try {
                current.close()
            } catch (_: Exception) {
            }
        }
    }

    override fun write(data: ByteArray) {
        val current = port
        if (!isOpen || current == null) throw TransportClosedException("A porta serial USB não está aberta.")
        try {
            current.write(data, WRITE_TIMEOUT_MS)
        } catch (exc: Exception) {
            throw TransportException("Falha ao escrever na porta serial USB: ${exc.message}")
        }
    }

    override fun readLine(timeoutMs: Long): String? {
        val current = port
        if (!isOpen || current == null) throw TransportClosedException("A porta serial USB não está aberta.")
        val deadline = System.currentTimeMillis() + timeoutMs
        val chunk = ByteArray(256)
        while (true) {
            val buffered = lineBuffer.toByteArray()
            val newline = buffered.indexOf('\n'.code.toByte())
            if (newline >= 0) {
                val line = String(buffered, 0, newline, Charsets.US_ASCII).trimEnd('\r')
                val rest = buffered.copyOfRange(newline + 1, buffered.size)
                lineBuffer = ByteArrayOutputStream()
                lineBuffer.write(rest)
                return line
            }
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) return null
            val wait = remaining.coerceAtMost(POLL_MS).toInt().coerceAtLeast(1)
            val count = try {
                current.read(chunk, wait)
            } catch (exc: Exception) {
                throw TransportException("Falha ao ler da porta serial USB: ${exc.message}")
            }
            if (count > 0) {
                lineBuffer.write(chunk, 0, count)
            }
        }
    }

    override fun readAvailable(timeoutMs: Long): String {
        val current = port
        if (!isOpen || current == null) throw TransportClosedException("A porta serial USB não está aberta.")
        val builder = StringBuilder()
        val existing = lineBuffer.toByteArray()
        if (existing.isNotEmpty()) {
            builder.append(String(existing, Charsets.US_ASCII))
            lineBuffer = ByteArrayOutputStream()
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        val chunk = ByteArray(256)
        while (System.currentTimeMillis() < deadline) {
            val wait = (deadline - System.currentTimeMillis()).coerceAtMost(POLL_MS).toInt().coerceAtLeast(1)
            val count = try {
                current.read(chunk, wait)
            } catch (exc: Exception) {
                throw TransportException("Falha ao ler da porta serial USB: ${exc.message}")
            }
            if (count > 0) {
                builder.append(String(chunk, 0, count, Charsets.US_ASCII))
            }
        }
        return builder.toString()
    }

    override fun drain() {
        lineBuffer = ByteArrayOutputStream()
        val current = port ?: return
        if (!isOpen) return
        val chunk = ByteArray(256)
        var guard = 0
        try {
            while (guard < 32) {
                val count = current.read(chunk, 1)
                if (count <= 0) break
                guard++
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val WRITE_TIMEOUT_MS = 2_000
        private const val POLL_MS = 100L

        fun hex(value: Int): String = String.format("%04x", value)

        fun describe(device: UsbDevice): String {
            val parts = ArrayList<String>()
            parts.add("VID ${hex(device.vendorId)} PID ${hex(device.productId)}")
            val manufacturer = try {
                device.manufacturerName
            } catch (_: Exception) {
                null
            }
            val product = try {
                device.productName
            } catch (_: Exception) {
                null
            }
            if (!manufacturer.isNullOrBlank()) parts.add("fabricante: $manufacturer")
            if (!product.isNullOrBlank()) parts.add("produto: $product")
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                if (intf.interfaceClass == UsbConstants.USB_CLASS_COMM ||
                    intf.interfaceClass == UsbConstants.USB_CLASS_CDC_DATA
                ) {
                    parts.add("interface CDC/ACM")
                }
            }
            val driver = try {
                UsbSerialProber.getDefaultProber().probeDevice(device)
            } catch (_: Exception) {
                null
            }
            parts.add(
                if (driver != null) "driver serial: ${driver.javaClass.simpleName}"
                else "sem driver serial reconhecido",
            )
            return parts.joinToString(", ")
        }

        fun chipName(device: UsbDevice): String? {
            val driver = try {
                UsbSerialProber.getDefaultProber().probeDevice(device)
            } catch (_: Exception) {
                null
            } ?: return "desconhecido"
            return driver.javaClass.simpleName
                .removeSuffix("SerialDriver")
                .removeSuffix("Driver")
        }

        /** Nome da classe do driver serial detectado, ou null se nenhum for compatível. */
        fun driverName(device: UsbDevice): String? {
            val driver = try {
                UsbSerialProber.getDefaultProber().probeDevice(device)
            } catch (_: Exception) {
                null
            } ?: return null
            return driver.javaClass.simpleName
        }
    }
}
