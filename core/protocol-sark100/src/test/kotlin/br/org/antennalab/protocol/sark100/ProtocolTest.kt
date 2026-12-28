package br.org.antennalab.protocol.sark100

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {

    @Test
    fun buildsCommands() {
        assertEquals("scan 7000000 7200000 25000", Sark100Protocol.scanCommand(7_000_000, 7_200_000, 25_000))
        assertEquals("imp", Sark100Protocol.impCommand())
        assertEquals("freq 14100000", Sark100Protocol.freqCommand(14_100_000))
        assertEquals("on", Sark100Protocol.onCommand())
        assertEquals("off", Sark100Protocol.offCommand())
        val bytes = Sark100Protocol.commandBytes("imp")
        assertEquals("imp\r\n", String(bytes, Charsets.US_ASCII))
    }

    @Test
    fun parsesRealCapturedLines() {
        // Linhas de um relato público com MINI60S (scan 7000000 7200000 25000).
        val lines = listOf(
            "1.27,57,0,58",
            "1.28,58,0,59",
            "1.29,59,0,60",
            "1.30,60,0,61",
            "1.32,62,0,63",
            "1.35,63,0,64",
            "1.38,63,16,65",
            "1.43,65,16,67",
        )
        for (line in lines) {
            val point = Sark100Protocol.parsePoint(line)
            assertNotNull("Linha válida rejeitada: $line", point)
            assertTrue(point!!.swr >= 1.0)
        }
        val p = Sark100Protocol.parsePoint("1.43,65,16,67")!!
        assertEquals(1.43, p.swr, 1e-9)
        assertEquals(65, p.resistanceOhm)
        assertEquals(16, p.reactanceMagnitudeOhm)
        assertEquals(67, p.impedanceMagnitudeOhm)
    }

    @Test
    fun acceptsCommaDecimalAndOverflowValue() {
        // A vírgula é separador de campos no protocolo; parseSwr aceita ponto ou vírgula.
        assertEquals(1.27, Sark100Protocol.parseSwr("1,27")!!, 1e-9)
        assertEquals(9.99, Sark100Protocol.parsePoint("9.99,9999,0,1")!!.swr, 1e-9)
    }

    @Test
    fun rejectsMalformedLines() {
        val bad = listOf(
            "",
            "1.27,57,0",
            "1.27,57,0,58,9",
            "abc,57,0,58",
            "0.50,50,0,50",
            "10.00,50,0,50",
            "1.27,-57,0,58",
            "1.27,57,0,999999",
            "1.27,57.5,0,58",
            "Start",
            "End",
            "1.2x,abc,0,50",
        )
        for (line in bad) {
            assertNull("Linha inválida aceita: $line", Sark100Protocol.parsePoint(line))
        }
    }

    @Test
    fun classifiesLines() {
        assertTrue(Sark100Protocol.classify("Start") is ResponseLine.Start)
        assertTrue(Sark100Protocol.classify("End") is ResponseLine.End)
        assertTrue(Sark100Protocol.classify("OK") is ResponseLine.Ok)
        assertTrue(Sark100Protocol.classify(">>") is ResponseLine.Prompt)
        assertTrue(Sark100Protocol.classify("   ") is ResponseLine.Blank)
        assertEquals("Error: invalid freq", (Sark100Protocol.classify("Error: invalid freq") as ResponseLine.Error).text)
        assertTrue(Sark100Protocol.classify("Command <xyz> not found") is ResponseLine.UnknownCommand)
        assertTrue(Sark100Protocol.classify("1.27,57,0,58") is ResponseLine.Point)
        assertTrue(Sark100Protocol.classify("SARK SWR Analyzer V05") is ResponseLine.Other)
    }

    @Test
    fun recognizesWelcomeLine() {
        assertTrue(Sark100Protocol.isWelcomeLine("SARK SWR Analyzer V05"))
        assertFalse(Sark100Protocol.isWelcomeLine(">>"))
    }

    @Test
    fun parserHandlesFullScan() {
        val parser = ScanStreamParser()
        val events = listOf(
            parser.feed("Start"),
            parser.feed("1.27,57,0,58"),
            parser.feed("1.28,58,0,59"),
            parser.feed("End"),
        )
        assertTrue(events[0] is ScanStreamParser.Event.Started)
        assertTrue(events[1] is ScanStreamParser.Event.Point)
        assertTrue(events[2] is ScanStreamParser.Event.Point)
        assertTrue(events[3] is ScanStreamParser.Event.Finished)
        assertTrue(parser.isDone)
    }

    @Test
    fun parserIgnoresPromptEchoAndBlank() {
        val parser = ScanStreamParser()
        assertTrue(parser.feed("") is ScanStreamParser.Event.Ignored)
        assertTrue(parser.feed(">>") is ScanStreamParser.Event.Ignored)
        assertTrue(parser.feed("scan 1000000 2000000 100000") is ScanStreamParser.Event.Ignored)
    }

    @Test
    fun parserDetectsMalformedAndOrderErrors() {
        val parser = ScanStreamParser()
        parser.feed("Start")
        val bad = parser.feed("garbage line")
        assertTrue(bad is ScanStreamParser.Event.Failure)
        assertEquals(ScanStreamParser.FailureKind.MALFORMED_LINE, (bad as ScanStreamParser.Event.Failure).kind)

        val parser2 = ScanStreamParser()
        val endWithoutStart = parser2.feed("End")
        assertEquals(
            ScanStreamParser.FailureKind.UNEXPECTED_END,
            (endWithoutStart as ScanStreamParser.Event.Failure).kind,
        )

        val parser3 = ScanStreamParser()
        val pointBeforeStart = parser3.feed("1.27,57,0,58")
        assertEquals(
            ScanStreamParser.FailureKind.MALFORMED_LINE,
            (pointBeforeStart as ScanStreamParser.Event.Failure).kind,
        )
    }

    @Test
    fun parserDetectsErrorAndUnknownCommand() {
        val parser = ScanStreamParser()
        val err = parser.feed("Error: expected step val")
        assertEquals(ScanStreamParser.FailureKind.ERROR_RESPONSE, (err as ScanStreamParser.Event.Failure).kind)
        val parser2 = ScanStreamParser()
        val unknown = parser2.feed("Command <x> not found")
        assertEquals(
            ScanStreamParser.FailureKind.UNKNOWN_COMMAND,
            (unknown as ScanStreamParser.Event.Failure).kind,
        )
    }
}
