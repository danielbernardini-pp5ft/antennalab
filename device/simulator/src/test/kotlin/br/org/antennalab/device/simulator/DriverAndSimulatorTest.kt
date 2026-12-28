package br.org.antennalab.device.simulator

import br.org.antennalab.device.api.DeviceNotIdentifiedException
import br.org.antennalab.device.api.ProtocolException
import br.org.antennalab.device.api.ScanException
import br.org.antennalab.device.api.Transport
import br.org.antennalab.device.api.TransportException
import br.org.antennalab.domain.SweepRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DriverAndSimulatorTest {

    @Test
    fun identifyReadsBannerAndProbesWithImp() {
        val analyzer = createSimulatedAnalyzer()
        val info = analyzer.identify()
        assertTrue(info.identified)
        assertTrue(info.simulated)
        assertTrue(info.banner.contains("SARK SWR Analyzer"))
        assertTrue(info.model.contains("MINI60S"))
        analyzer.close()
    }

    @Test(expected = DeviceNotIdentifiedException::class)
    fun identifyFailsWithoutResponse() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(identifyNoResponse = true))
        analyzer.identify()
    }

    @Test
    fun scanLoad50ProducesExpectedPoints() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(antenna = AntennaModel.load50()))
        analyzer.identify()
        val request = SweepRequest(7_000_000, 7_200_000, 25_000)
        val progress = ArrayList<Int>()
        val result = analyzer.scan(request, onPoint = { progress.add(it.index) })
        assertTrue(result.completed)
        assertTrue(result.simulated)
        assertEquals(8, result.points.size)
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7), progress)
        assertEquals(7_000_000L, result.points.first().frequencyHz)
        assertEquals(7_175_000L, result.points.last().frequencyHz)
        assertTrue(result.points.all { it.swr == 1.0 })
        assertTrue(result.points.all { it.resistanceOhm == 50 && it.reactanceMagnitudeOhm == 0 })
        analyzer.close()
    }

    @Test
    fun scanDipoleFindsMinimumSwrAtResonance() {
        val analyzer = createSimulatedAnalyzer(
            SimulatorConfig(antenna = AntennaModel.dipole(centerHz = 7_100_000, halfBandWidthHz = 80_000)),
        )
        analyzer.identify()
        val result = analyzer.scan(SweepRequest(7_000_000, 7_200_000, 10_000))
        assertTrue(result.completed)
        assertEquals(20, result.points.size)
        val best = result.points.minByOrNull { it.swr }!!
        assertEquals(7_100_000L, best.frequencyHz)
        assertEquals(1.0, best.swr, 0.001)
        // Longe da ressonância a ROE deve ser bem maior.
        assertTrue(result.points.first().swr > 3.0)
        // O protocolo não informa o sinal da reatância; o modelo interno tem sinal,
        // mas o ponto exportado só tem o módulo.
        assertTrue(result.points.all { it.reactanceMagnitudeOhm >= 0 })
    }

    @Test
    fun cancelStopsAfterRequestedPoints() {
        val analyzer = createSimulatedAnalyzer()
        analyzer.identify()
        var count = 0
        val result = analyzer.scan(
            SweepRequest(7_000_000, 7_200_000, 25_000),
            onPoint = { count++ },
            isCancelled = { count >= 3 },
        )
        assertFalse(result.completed)
        assertEquals(3, result.points.size)
        assertTrue(result.errorMessage!!.contains("interrompida"))
    }

    @Test
    fun malformedLineAbortsScan() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(scanFaults = ScanFaults(malformedAtPoint = 2)))
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria falhar com linha malformada.")
        } catch (exc: ScanException) {
            assertTrue(exc.message!!.contains("Resposta inesperada"))
        }
    }

    @Test
    fun timeoutAbortsScan() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(scanFaults = ScanFaults(failAfterPoints = 3)))
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria falhar por timeout.")
        } catch (exc: ScanException) {
            assertTrue(exc.message!!.contains("Tempo esgotado"))
            assertTrue(exc.message!!.contains("3"))
        }
    }

    @Test
    fun disconnectDuringScanThrowsTransportException() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(scanFaults = ScanFaults(disconnectAtPoint = 2)))
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria falhar por desconexão.")
        } catch (exc: TransportException) {
            assertTrue(exc.message!!.contains("desconectado"))
        }
    }

    @Test
    fun extraPointsAreRejected() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(scanFaults = ScanFaults(extraPoints = 1)))
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria rejeitar pontos extras.")
        } catch (exc: ProtocolException) {
            assertTrue(exc.message!!.contains("mais pontos"))
        } catch (exc: ScanException) {
            assertTrue(exc.message!!.contains("divergente"))
        }
    }

    @Test
    fun endWithoutStartAbortsScan() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(scanFaults = ScanFaults(dropStart = true)))
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria falhar.")
        } catch (exc: ScanException) {
            assertTrue(exc.message!!.contains("Start") || exc.message!!.contains("inesperada"))
        }
    }

    @Test
    fun missingEndTimesOut() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(scanFaults = ScanFaults(omitEnd = true)))
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria falhar por falta de End.")
        } catch (exc: ScanException) {
            assertTrue(exc.message!!.contains("Tempo esgotado"))
        }
    }

    @Test
    fun errorResponseAbortsScan() {
        val analyzer = createSimulatedAnalyzer(
            SimulatorConfig(scanFaults = ScanFaults(errorResponse = "Error: expected step val")),
        )
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria falhar com erro do aparelho.")
        } catch (exc: ScanException) {
            assertTrue(exc.message!!.contains("expected step val"))
        }
    }

    @Test
    fun unknownCommandAbortsScan() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(scanFaults = ScanFaults(unknownCommand = true)))
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria falhar com comando desconhecido.")
        } catch (exc: ScanException) {
            assertTrue(exc.message!!.contains("não reconhecido"))
        }
    }

    @Test
    fun zeroPointsAbortsScan() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(scanFaults = ScanFaults(zeroPoints = true)))
        analyzer.identify()
        try {
            analyzer.scan(SweepRequest(7_000_000, 7_200_000, 25_000))
            fail("Deveria falhar sem pontos.")
        } catch (exc: ScanException) {
            assertTrue(exc.message!!.contains("sem pontos"))
        }
    }

    @Test
    fun invalidRequestIsRejectedBeforeSending() {
        val recording = RecordingTransport(SimulatedSark100Transport())
        val analyzer = br.org.antennalab.device.sark100.Sark100Analyzer(
            transport = recording,
            identifyTimeoutMs = 0,
            pointTimeoutMs = 200,
        )
        try {
            analyzer.scan(SweepRequest(60_000_000, 1_000_000, 25_000))
            fail("Deveria rejeitar faixa invertida.")
        } catch (exc: IllegalArgumentException) {
            assertTrue(recording.writes.isEmpty())
        }
    }

    @Test
    fun measureAtUsesFreqAndImpCommands() {
        val recording = RecordingTransport(
            SimulatedSark100Transport(SimulatorConfig(antenna = AntennaModel.load50())),
        )
        val analyzer = br.org.antennalab.device.sark100.Sark100Analyzer(
            transport = recording,
            identifyTimeoutMs = 0,
            commandTimeoutMs = 500,
        )
        val point = analyzer.measureAt(14_200_000)
        assertEquals(14_200_000L, point.frequencyHz)
        assertEquals(1.0, point.swr, 1e-9)
        assertEquals(50, point.resistanceOhm)
        assertEquals(listOf("freq 14200000", "imp"), recording.writes)
    }

    @Test(expected = IllegalArgumentException::class)
    fun measureAtRejectsOutOfRange() {
        val analyzer = createSimulatedAnalyzer()
        analyzer.measureAt(144_000_000)
    }

    @Test
    fun simulatorRepliesToKnownCommands() {
        val transport = SimulatedSark100Transport(SimulatorConfig(echoCommands = false))
        transport.open(57_600)
        val banner = transport.readAvailable(0)
        assertTrue(banner.contains("SARK SWR Analyzer V05"))
        fun send(command: String): String {
            transport.write((command + "\r\n").toByteArray())
            val reply = transport.readLine(100) ?: error("sem resposta para $command")
            assertEquals(">>", transport.readLine(100))
            return reply
        }
        assertEquals("OK", send("freq 14100000"))
        assertTrue(send("imp").matches(Regex("^1\\.00,[0-9]+,[0-9]+,[0-9]+$")))
        assertTrue(send("xyz").contains("Command <xyz> not found"))
        assertEquals("Error: expected step val", send("scan 7000000 7200000 0"))
        assertEquals("Error: expected step val", send("scan 7000000 7200000"))
        assertEquals("Error: expected freq val", send("scan 61000000 62000000 10000"))
        transport.close()
    }

    @Test
    fun simulatorDelayPerPointIsApplied() {
        val analyzer = createSimulatedAnalyzer(SimulatorConfig(delayPerPointMs = 5))
        analyzer.identify()
        val start = System.currentTimeMillis()
        val result = analyzer.scan(SweepRequest(7_000_000, 7_100_000, 25_000))
        val elapsed = System.currentTimeMillis() - start
        assertEquals(4, result.points.size)
        assertTrue("Deveria levar ao menos 15 ms, levou $elapsed", elapsed >= 15)
    }

    @Test
    fun applyCommandsThatChangeStateOnlyExplicitly() {
        val recording = RecordingTransport(SimulatedSark100Transport())
        val analyzer = br.org.antennalab.device.sark100.Sark100Analyzer(
            transport = recording,
            identifyTimeoutMs = 0,
            commandTimeoutMs = 500,
            pointTimeoutMs = 500,
        )
        analyzer.identify()
        analyzer.scan(SweepRequest(7_000_000, 7_050_000, 25_000))
        // Durante identificação e varredura, apenas imp e scan são enviados.
        assertTrue(recording.writes.all { it == "imp" || it.startsWith("scan ") })
        assertFalse(recording.writes.any { it == "freq" || it == "on" || it == "off" })
    }

    @Test
    fun serialOpenFailurePropagatesWithoutCrash() {
        val failing = object : Transport {
            override val isOpen: Boolean = false
            override fun open(baudRate: Int) {
                throw TransportException("Falha ao abrir a porta serial USB: permissão negada (simulado).")
            }
            override fun close() {}
            override fun write(data: ByteArray) {}
            override fun readLine(timeoutMs: Long): String? = null
            override fun readAvailable(timeoutMs: Long): String = ""
            override fun drain() {}
        }
        val analyzer = br.org.antennalab.device.sark100.Sark100Analyzer(
            transport = failing,
            identifyTimeoutMs = 0,
            commandTimeoutMs = 50,
        )
        try {
            analyzer.identify()
            fail("Deveria propagar a falha de abertura serial.")
        } catch (exc: TransportException) {
            assertTrue(exc.message!!.contains("porta serial"))
        }
    }

    @Test
    fun identifyTimesOutWhenDeviceStaysSilent() {
        val silent = object : Transport {
            override var isOpen: Boolean = false
                private set
            override fun open(baudRate: Int) {
                isOpen = true
            }
            override fun close() {
                isOpen = false
            }
            override fun write(data: ByteArray) {}
            override fun readLine(timeoutMs: Long): String? = null
            override fun readAvailable(timeoutMs: Long): String = "SARK SWR Analyzer V05\r\n"
            override fun drain() {}
        }
        val analyzer = br.org.antennalab.device.sark100.Sark100Analyzer(
            transport = silent,
            identifyTimeoutMs = 0,
            commandTimeoutMs = 60,
        )
        try {
            analyzer.identify()
            fail("Deveria falhar sem resposta ao teste imp.")
        } catch (exc: DeviceNotIdentifiedException) {
            assertTrue(exc.message!!.contains("não respondeu"))
        }
    }

    @Test
    fun reconnectAfterCloseWorksAgain() {
        val analyzer = createSimulatedAnalyzer()
        val info1 = analyzer.identify()
        assertTrue(info1.identified)
        analyzer.close()
        val info2 = analyzer.identify()
        assertTrue(info2.identified)
        val result = analyzer.scan(SweepRequest(7_000_000, 7_050_000, 25_000))
        assertTrue(result.completed)
        assertEquals(2, result.points.size)
        analyzer.close()
    }

    private class RecordingTransport(private val inner: SimulatedSark100Transport) : Transport {
        val writes = ArrayList<String>()
        override val isOpen: Boolean get() = inner.isOpen
        override fun open(baudRate: Int) = inner.open(baudRate)
        override fun close() = inner.close()
        override fun write(data: ByteArray) {
            writes.add(String(data, Charsets.US_ASCII).trim())
            inner.write(data)
        }
        override fun readLine(timeoutMs: Long): String? = inner.readLine(timeoutMs)
        override fun readAvailable(timeoutMs: Long): String = inner.readAvailable(timeoutMs)
        override fun drain() = inner.drain()
    }
}
