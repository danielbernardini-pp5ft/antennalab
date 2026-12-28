package br.org.antennalab.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {

    private fun point(index: Int, freq: Long, swr: Double) =
        SweepPoint(index, freq, swr, 50, 0, 50)

    @Test
    fun capturedMini60sScanCountsEightPoints() {
        // Relato real de MINI60S: scan 7000000 7200000 25000 devolveu 8 linhas.
        val request = SweepRequest(7_000_000, 7_200_000, 25_000)
        assertEquals(8, request.expectedPoints())
        request.validate()
    }

    @Test
    fun endIsExclusiveWhenDivisible() {
        val request = SweepRequest(1_000_000, 1_100_000, 25_000)
        assertEquals(4, request.expectedPoints())
    }

    @Test
    fun endIsRoundedUpWhenNotDivisible() {
        val request = SweepRequest(1_000_000, 1_090_000, 25_000)
        assertEquals(4, request.expectedPoints())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFrequencyBelowRange() {
        SweepRequest(500_000, 7_200_000, 25_000).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEndAboveRange() {
        SweepRequest(7_000_000, 61_000_000, 25_000).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEndNotGreaterThanStart() {
        SweepRequest(7_000_000, 7_000_000, 25_000).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroStep() {
        SweepRequest(7_000_000, 7_200_000, 0).validate()
    }

    @Test
    fun reflectionAndReturnLoss() {
        assertEquals(0.0, RfMath.reflectionCoefficient(1.0), 1e-12)
        assertEquals(1.0 / 3.0, RfMath.reflectionCoefficient(2.0), 1e-12)
        assertTrue(RfMath.returnLossDb(1.0).isInfinite())
        assertEquals(9.5424, RfMath.returnLossDb(2.0), 0.001)
        assertEquals(0.0, RfMath.mismatchLossDb(1.0), 1e-12)
    }

    @Test
    fun swrFromImpedance() {
        assertEquals(1.0, RfMath.swrFromResistanceReactance(50.0, 0.0), 1e-9)
        assertEquals(1.221, RfMath.swrFromResistanceReactance(50.0, 10.0), 0.001)
        assertEquals(3.0, RfMath.swrFromResistanceReactance(150.0, 0.0), 0.001)
    }

    @Test
    fun antennaLengthCalculations() {
        val lambda = RfMath.wavelengthMeters(7_100_000.0)
        assertEquals(42.2243, lambda, 0.001)
        assertEquals(20.0565, RfMath.halfWaveDipoleMeters(7_100_000.0), 0.001)
        assertEquals(10.0283, RfMath.quarterWaveVerticalMeters(7_100_000.0), 0.001)
        assertEquals(7.1, RfMath.approximateQ(7_100_000, 1_000_000)!!, 1e-9)
    }

    @Test
    fun analysisFindsResonanceAndBandwidth() {
        val points = listOf(
            point(0, 6_900_000, 3.0),
            point(1, 7_000_000, 1.8),
            point(2, 7_050_000, 1.2),
            point(3, 7_100_000, 1.05),
            point(4, 7_150_000, 1.4),
            point(5, 7_200_000, 2.2),
        )
        val result = Analyzer.analyze(points, 2.0)
        assertEquals(7_100_000L, result.resonanceHz)
        assertEquals(1.05, result.minSwr!!, 1e-9)
        assertEquals(3, result.resonanceIndex)
        assertNotNull(result.bandwidth)
        assertEquals(7_000_000L, result.bandwidth!!.startHz)
        assertEquals(7_150_000L, result.bandwidth!!.endHz)
        assertFalse(result.bandwidth!!.limitedByRange)
        assertTrue(result.message.contains("Ressonância"))
    }

    @Test
    fun analysisMarksBandwidthLimitedByRange() {
        val points = listOf(
            point(0, 7_000_000, 1.5),
            point(1, 7_050_000, 1.2),
            point(2, 7_100_000, 1.8),
        )
        val result = Analyzer.analyze(points, 2.0)
        assertTrue(result.bandwidth!!.limitedByRange)
        assertTrue(result.message.contains("limite da varredura"))
    }

    @Test
    fun analysisWhenMinimumIsAboveLimit() {
        val points = listOf(point(0, 7_000_000, 3.0), point(1, 7_050_000, 2.5))
        val result = Analyzer.analyze(points, 2.0)
        assertEquals(7_050_000L, result.resonanceHz)
        assertNull(result.bandwidth)
        assertTrue(result.message.contains("acima do limite"))
    }

    @Test(expected = DataError::class)
    fun analysisRejectsEmptyList() {
        Analyzer.analyze(emptyList(), 2.0)
    }

    @Test
    fun nearestPointWorks() {
        val points = listOf(point(0, 7_000_000, 1.2), point(1, 7_050_000, 1.1))
        assertEquals(7_050_000L, Analyzer.nearestPoint(points, 7_040_000)!!.frequencyHz)
    }

    @Test
    fun formattingIsStable() {
        assertEquals("1.27:1", Formatting.swr(1.27))
        assertEquals("7.05", Formatting.mhz(7_050_000))
        assertEquals("14", Formatting.mhz(14_000_000))
        assertEquals("50 Ω", Formatting.ohms(50))
        assertEquals("9.54 dB", Formatting.db(9.5424))
        val row = Formatting.pointRow(SweepPoint(0, 7_050_000, 1.2, 45, 10, 46))
        assertTrue(row.contains("Frequência 7.05 MHz"))
        assertTrue(row.contains("ROE 1.20:1"))
        assertTrue(row.contains("Resistência 45 Ω"))
        assertTrue(row.contains("Reatância módulo 10 Ω"))
    }
}
