package br.org.antennalab.device.simulator

import br.org.antennalab.device.api.Transport
import br.org.antennalab.device.api.TransportClosedException
import br.org.antennalab.device.api.TransportException
import br.org.antennalab.protocol.sark100.Sark100Protocol
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Modelo de antena usado pelo simulador. Produz R, X (com sinal interno) e ROE
 * para uma frequência. O sinal de X é descartado na saída, como no MINI60S real.
 */
class AntennaModel(private val impedancAt: (Long) -> Triple<Double, Double, Double>) {
    // Retorna (R, X, Z) em ohms.
    fun measure(freqHz: Long): SimulatedPoint {
        val (r, x, z) = impedancAt(freqHz)
        val rr = r.coerceAtLeast(0.0)
        val xx = x
        val swr = swrFromImpedance(rr, xx)
        val zz = if (z > 0.0) z else hypot(rr, xx)
        return SimulatedPoint(
            swr = swr.coerceIn(1.0, 9.99),
            r = rr.roundToInt().coerceIn(0, 65_535),
            x = abs(xx).roundToInt().coerceIn(0, 65_535),
            z = zz.roundToInt().coerceIn(0, 2000),
        )
    }

    companion object {
        fun load50(): AntennaModel = AntennaModel { Triple(50.0, 0.0, 50.0) }

        fun open(): AntennaModel = AntennaModel { Triple(2000.0, 0.0, 2000.0) }

        fun short(): AntennaModel = AntennaModel { Triple(0.0, 0.0, 0.0) }

        fun fixed(swr: Double, r: Int, x: Int, z: Int): AntennaModel =
            AntennaModel { Triple(r.toDouble(), x.toDouble(), z.toDouble()) }

        /**
         * Dipolo ressonante em [centerHz]. Quanto mais longe do centro, maior a ROE.
         * [halfBandWidthHz] controla a largura aproximada.
         */
        fun dipole(centerHz: Long, halfBandWidthHz: Long = centerHz / 40): AntennaModel =
            AntennaModel { f ->
                val d = (f - centerHz).toDouble() / halfBandWidthHz.coerceAtLeast(1L).toDouble()
                val r = 50.0 + 900.0 * d * d
                val x = 180.0 * d
                Triple(r, x, hypot(r, x))
            }

        fun swrFromImpedance(r: Double, x: Double, z0: Double = 50.0): Double {
            val num = hypot(r - z0, x)
            val den = hypot(r + z0, x)
            if (den == 0.0) return 9.99
            val g = (num / den).coerceIn(0.0, 0.999)
            return (1.0 + g) / (1.0 - g)
        }
    }
}

data class SimulatedPoint(val swr: Double, val r: Int, val x: Int, val z: Int)

/** Falhas que podem ser injetadas na próxima varredura. */
data class ScanFaults(
    val errorResponse: String? = null,
    val unknownCommand: Boolean = false,
    val failAfterPoints: Int? = null,
    val malformedAtPoint: Int? = null,
    val disconnectAtPoint: Int? = null,
    val omitEnd: Boolean = false,
    val dropStart: Boolean = false,
    val extraPoints: Int = 0,
    val zeroPoints: Boolean = false,
)

data class SimulatorConfig(
    var banner: String = "\r\nSARK SWR Analyzer V05\r\n\r\n>>",
    var echoCommands: Boolean = false,
    var delayPerPointMs: Long = 0,
    var antenna: AntennaModel = AntennaModel.load50(),
    var identifyNoResponse: Boolean = false,
    var scanFaults: ScanFaults = ScanFaults(),
    var disconnectAll: Boolean = false,
)

/**
 * Simulador do protocolo PC Link do SARK100/MINI60S.
 *
 * É um transporte separado do hardware real. O driver [Sark100Analyzer] é o mesmo.
 * Testes com este simulador NÃO comprovam compatibilidade física.
 */
class SimulatedSark100Transport(private val config: SimulatorConfig = SimulatorConfig()) : Transport {

    override var isOpen: Boolean = false
        private set

    private val output = ArrayDeque<String>()
    private val input = StringBuilder()
    private var currentFreqHz = 14_100_000L
    private var ddsOn = false
    private var scanStartedAt = 0L
    private var faultDisconnectPending = false

    override fun open(baudRate: Int) {
        if (baudRate != Sark100Protocol.BAUD_RATE) {
            throw TransportException("Simulador espera 57600 baud.")
        }
        isOpen = true
        output.clear()
        input.clear()
        currentFreqHz = 14_100_000L
        ddsOn = false
        faultDisconnectPending = false
        if (!config.identifyNoResponse) {
            config.banner.split("\r\n", "\n").forEach { line ->
                output.add(line)
            }
        }
    }

    override fun close() {
        isOpen = false
        output.clear()
        input.clear()
    }

    override fun write(data: ByteArray) {
        ensureOpen()
        if (config.disconnectAll) throw TransportException("Dispositivo desconectado (simulado).")
        input.append(String(data, Charsets.US_ASCII))
        while (true) {
            val idx = input.indexOf("\n")
            if (idx < 0) break
            var line = input.substring(0, idx)
            input.delete(0, idx + 1)
            if (line.endsWith("\r")) line = line.dropLast(1)
            processCommand(line.trim())
        }
    }

    override fun readLine(timeoutMs: Long): String? {
        ensureOpen()
        if (config.disconnectAll) throw TransportException("Dispositivo desconectado (simulado).")
        if (faultDisconnectPending) {
            faultDisconnectPending = false
            throw TransportException("Cabo desconectado no meio da varredura (simulado).")
        }
        val line = output.pollFirst() ?: return null
        if (config.delayPerPointMs > 0 && looksLikePointLine(line)) {
            try {
                Thread.sleep(config.delayPerPointMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        return line
    }

    override fun readAvailable(timeoutMs: Long): String {
        ensureOpen()
        val builder = StringBuilder()
        while (output.isNotEmpty()) {
            builder.append(output.pollFirst()).append("\r\n")
        }
        return builder.toString()
    }

    override fun drain() {
        output.clear()
        input.setLength(0)
    }

    private fun ensureOpen() {
        if (!isOpen) throw TransportClosedException("Porta serial não está aberta (simulador).")
    }

    private fun looksLikePointLine(line: String): Boolean = line.count { it == ',' } == 3

    private fun enqueueLine(line: String) {
        if (config.echoCommands) output.add(lastCommand)
        output.add(line)
    }

    private var lastCommand: String = ""

    private fun enqueueReply(vararg lines: String) {
        output.addAll(lines.toList())
    }

    private fun processCommand(command: String) {
        if (config.identifyNoResponse) return
        lastCommand = command
        val clean = command.substringBefore(' ')
        val args = command.substringAfter(' ', "").split(' ').filter { it.isNotEmpty() }

        if (config.echoCommands) output.add(command)

        when (clean) {
            "on" -> {
                if (!ddsOn && currentFreqHz <= 0) {
                    enqueueReply("Error: freq not set", ">>")
                } else {
                    ddsOn = true
                    enqueueReply("OK", ">>")
                }
            }
            "off" -> {
                ddsOn = false
                enqueueReply("OK", ">>")
            }
            "freq" -> {
                val f = args.getOrNull(0)?.toLongOrNull()
                if (f == null || f !in 1_000_000L..60_000_000L) {
                    enqueueReply("Error: invalid freq", ">>")
                } else {
                    currentFreqHz = f
                    enqueueReply("OK", ">>")
                }
            }
            "imp" -> {
                val p = config.antenna.measure(currentFreqHz)
                enqueueReply("${formatSwr(p.swr)},${p.r},${p.x},${p.z}", ">>")
            }
            "raw" -> {
                enqueueReply("257300,165500,31800,214500", ">>")
            }
            "scan", "scanr" -> processScan(args, raw = clean == "scanr")
            else -> {
                enqueueReply("Command <$command> not found", ">>")
            }
        }
    }

    private fun processScan(args: List<String>, raw: Boolean) {
        val faults = config.scanFaults
        if (raw) {
            // scanr existe no protocolo; usado apenas para compatibilidade do simulador.
        }
        if (faults.unknownCommand) {
            enqueueReply("Command <scan> not found", ">>")
            return
        }
        val start = args.getOrNull(0)?.toLongOrNull()
        val end = args.getOrNull(1)?.toLongOrNull()
        if (start == null || start !in 1_000_000L..60_000_000L) {
            enqueueReply("Error: expected freq val", ">>")
            return
        }
        if (end == null || end !in 1_000_000L..60_000_000L) {
            enqueueReply("Error: invalid freq", ">>")
            return
        }
        val step = args.getOrNull(2)?.toLongOrNull()
        if (step == null || step <= 0) {
            enqueueReply("Error: expected step val", ">>")
            return
        }
        faults.errorResponse?.let {
            enqueueReply(it, ">>")
            return
        }
        if (end <= start) {
            enqueueReply("Error: invalid freq", ">>")
            return
        }

        if (faults.zeroPoints) {
            enqueueReply("Start", "End", ">>")
            return
        }

        if (!faults.dropStart) output.add("Start")
        var emitted = 0
        var freq = start
        while (freq < end) {
            if (faults.failAfterPoints != null && emitted >= faults.failAfterPoints) {
                // Simula travamento: não envia mais nada e não envia End.
                return
            }
            if (faults.disconnectAtPoint != null && emitted >= faults.disconnectAtPoint) {
                faultDisconnectPending = true
                return
            }
            if (faults.malformedAtPoint != null && emitted == faults.malformedAtPoint) {
                output.add("1.2x,abc,0,50")
            } else {
                val p = config.antenna.measure(freq)
                if (raw) {
                    output.add("${p.r},${p.x},${p.z},${p.z}")
                } else {
                    output.add("${formatSwr(p.swr)},${p.r},${p.x},${p.z}")
                }
            }
            emitted++
            freq += step
        }
        for (i in 0 until faults.extraPoints) {
            val p = config.antenna.measure(freq)
            output.add("${formatSwr(p.swr)},${p.r},${p.x},${p.z}")
        }
        if (!faults.omitEnd) output.add("End")
        output.add(">>")
    }

    private fun formatSwr(swr: Double): String {
        val hundredths = (swr * 100.0).roundToInt().coerceIn(100, 999)
        val text = hundredths.toString().padStart(3, '0')
        return "${text[0]}.${text.substring(1)}"
    }
}

/** Fábrica do analisador simulado, usando o mesmo driver do equipamento real. */
fun createSimulatedAnalyzer(config: SimulatorConfig = SimulatorConfig()): br.org.antennalab.device.sark100.Sark100Analyzer =
    br.org.antennalab.device.sark100.Sark100Analyzer(
        transport = SimulatedSark100Transport(config),
        identifyTimeoutMs = 0,
        commandTimeoutMs = 1_000,
        pointTimeoutMs = 1_000,
        simulated = true,
        extraDeviceInfo = br.org.antennalab.domain.DeviceInfo(
            model = "MINI60S (simulador)",
            banner = "SIMULADOR: SARK SWR Analyzer V05",
            simulated = true,
        ),
    )
