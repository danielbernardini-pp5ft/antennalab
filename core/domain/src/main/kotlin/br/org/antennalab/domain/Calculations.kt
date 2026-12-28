package br.org.antennalab.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sqrt

/** Fórmulas derivadas da ROE medida pelo equipamento. */
object RfMath {

    const val SPEED_OF_LIGHT_MPS = 299_792_458.0
    const val DEFAULT_Z0 = 50.0

    /** Módulo do coeficiente de reflexão a partir da ROE. */
    fun reflectionCoefficient(swr: Double): Double {
        require(swr >= 1.0) { "A ROE deve ser maior ou igual a 1." }
        return (swr - 1.0) / (swr + 1.0)
    }

    /** Perda de retorno em dB. Infinito quando o coeficiente de reflexão é zero. */
    fun returnLossDb(swr: Double): Double {
        val g = reflectionCoefficient(swr)
        if (g <= 0.0) return Double.POSITIVE_INFINITY
        return -20.0 * log10(g)
    }

    /** Perda por descasamento em dB. */
    fun mismatchLossDb(swr: Double): Double {
        val g = reflectionCoefficient(swr)
        val value = 1.0 - g * g
        if (value <= 0.0) return Double.POSITIVE_INFINITY
        return -10.0 * log10(value)
    }

    /** ROE a partir de R e X (com sinal) para uma impedância de referência. */
    fun swrFromResistanceReactance(r: Double, x: Double, z0: Double = DEFAULT_Z0): Double {
        require(z0 > 0.0) { "A impedância de referência deve ser maior que zero." }
        val dr = r - z0
        val dx = x
        val num = hypot(dr, dx)
        val den = hypot(r + z0, x)
        if (den == 0.0) return Double.POSITIVE_INFINITY
        val g = num / den
        return (1.0 + g) / (1.0 - g)
    }

    /** Impedância complexa a partir de ROE e resistência (sinal de X não é recuperável). */
    fun reactanceMagnitudeFromSwrAndR(swr: Double, r: Double, z0: Double = DEFAULT_Z0): Double? {
        if (swr < 1.0 || r < 0.0) return null
        val g = reflectionCoefficient(swr)
        // |Z - Z0| = g * |Z + Z0|; com Z = R + jX:
        // R^2 + X^2 - 2*Z0*R + Z0^2 = g^2 * (R^2 + X^2 + 2*Z0*R + Z0^2)
        val a = 1.0 - g * g
        if (a == 0.0) return null
        val value = (2.0 * z0 * r * (1.0 + g * g) - z0 * z0 * a) / a - r * r
        return if (value <= 0.0) 0.0 else sqrt(value)
    }

    fun phaseDegrees(r: Double, x: Double): Double = Math.toDegrees(atan2(x, r))

    /** Comprimento de onda em metros. */
    fun wavelengthMeters(frequencyHz: Double): Double {
        require(frequencyHz > 0.0) { "A frequência deve ser maior que zero." }
        return SPEED_OF_LIGHT_MPS / frequencyHz
    }

    /**
     * Dipolo de meia onda: L = 0,95 * lambda / 2.
     * O fator de velocidade padrão de 0,95 é uma aproximação prática; pode ser alterado.
     */
    fun halfWaveDipoleMeters(frequencyHz: Double, velocityFactor: Double = 0.95): Double {
        require(velocityFactor > 0.0) { "O fator de velocidade deve ser maior que zero." }
        return velocityFactor * wavelengthMeters(frequencyHz) / 2.0
    }

    /** Vertical de quarto de onda com plano de terra: L = fator * lambda / 4. */
    fun quarterWaveVerticalMeters(frequencyHz: Double, velocityFactor: Double = 0.95): Double {
        require(velocityFactor > 0.0) { "O fator de velocidade deve ser maior que zero." }
        return velocityFactor * wavelengthMeters(frequencyHz) / 4.0
    }

    /** Radiais de um plano de terra; valor prático próximo de um quarto de onda. */
    fun radialLengthMeters(frequencyHz: Double, velocityFactor: Double = 0.95): Double =
        quarterWaveVerticalMeters(frequencyHz, velocityFactor)

    /** Fator Q aproximado para estimativa de largura de banda de antena ressonante. */
    fun approximateQ(resonanceHz: Long, bandwidthHz: Long): Double? {
        if (resonanceHz <= 0 || bandwidthHz <= 0) return null
        return resonanceHz.toDouble() / bandwidthHz.toDouble()
    }
}

/**
 * Análise de uma varredura usando apenas os dados fornecidos pelo MINI60S.
 * Não tenta inferir sinal de reatância, fase, S11 complexo ou S21.
 */
object Analyzer {

    /**
     * Encontra a ressonância (menor ROE) e a faixa contínua com ROE <= limite
     * que contém o ponto de ressonância.
     *
     * @throws DataError se a lista estiver vazia.
     */
    fun analyze(points: List<SweepPoint>, swrLimit: Double = 2.0): AnalysisResult {
        if (points.isEmpty()) throw DataError("Não há pontos para analisar.")
        require(swrLimit >= 1.0) { "O limite de ROE deve ser maior ou igual a 1." }

        var minIndex = 0
        for (i in 1 until points.size) {
            if (points[i].swr < points[minIndex].swr) minIndex = i
        }
        val minPoint = points[minIndex]
        val resonanceHz = minPoint.frequencyHz

        // Região contínua com ROE <= limite ao redor do ponto mínimo.
        if (minPoint.swr > swrLimit) {
            return AnalysisResult(
                resonanceHz = resonanceHz,
                minSwr = minPoint.swr,
                resonanceIndex = minIndex,
                bandwidth = null,
                swrLimit = swrLimit,
                returnLossAtResonanceDb = safeReturnLoss(minPoint.swr),
                message = "A menor ROE (${Formatting.swr(minPoint.swr)}) fica acima do limite " +
                    "de ${Formatting.swr(swrLimit)}. Não há faixa abaixo do limite nos pontos medidos.",
            )
        }

        var left = minIndex
        while (left > 0 && points[left - 1].swr <= swrLimit) left--
        var right = minIndex
        while (right < points.size - 1 && points[right + 1].swr <= swrLimit) right++

        val startHz = points[left].frequencyHz
        val endHz = points[right].frequencyHz
        val limited = left == 0 && right == points.size - 1
        val region = BandwidthRegion(startHz, endHz, limited)
        val message = StringBuilder().apply {
            append("Ressonância estimada em ${Formatting.mhz(resonanceHz)} MHz, ")
            append("ROE ${Formatting.swr(minPoint.swr)}. ")
            append("Faixa abaixo de ${Formatting.swr(swrLimit)}: ")
            append("${Formatting.mhz(startHz)} a ${Formatting.mhz(endHz)} MHz ")
            append("(largura ${Formatting.mhz(region.widthHz)} MHz). ")
            if (limited) append("A região atingiu o limite da varredura. ")
            append("Resultado limitado pela resolução do passo.")
        }.toString()

        return AnalysisResult(
            resonanceHz = resonanceHz,
            minSwr = minPoint.swr,
            resonanceIndex = minIndex,
            bandwidth = region,
            swrLimit = swrLimit,
            returnLossAtResonanceDb = safeReturnLoss(minPoint.swr),
            message = message,
        )
    }

    /** Ponto medido mais próximo de uma frequência. */
    fun nearestPoint(points: List<SweepPoint>, frequencyHz: Long): SweepPoint? {
        if (points.isEmpty()) return null
        return points.minByOrNull { abs(it.frequencyHz - frequencyHz) }
    }

    /** Converte R + jX (com sinal informado pelo usuário) em ROE para 50 ohms. */
    fun swrFromImpedance(r: Double, x: Double, z0: Double = RfMath.DEFAULT_Z0): Double =
        RfMath.swrFromResistanceReactance(r, x, z0)

    private fun safeReturnLoss(swr: Double): Double? = try {
        RfMath.returnLossDb(swr).takeIf { it.isFinite() }
    } catch (_: IllegalArgumentException) {
        null
    }
}

object Formatting {
    private const val LOCALE = "en-US"

    fun swr(value: Double): String = String.format(java.util.Locale.US, "%.2f", value) + ":1"

    fun ohms(value: Int): String = "$value Ω"

    fun mhz(hz: Long): String {
        val mhz = hz / 1_000_000.0
        return String.format(java.util.Locale.US, "%.6f", mhz).trimEnd('0').trimEnd('.')
    }

    fun khz(hz: Long): String {
        val khz = hz / 1_000.0
        return java.lang.String.format(java.util.Locale.US, "%.3f", khz).trimEnd('0').trimEnd('.')
    }

    fun hz(hz: Long): String = "$hz Hz"

    fun db(value: Double?): String =
        if (value == null || value.isNaN()) "não disponível"
        else String.format(java.util.Locale.US, "%.2f dB", value)

    fun meters(value: Double): String = String.format(java.util.Locale.US, "%.3f m", value)

    fun pointRow(point: SweepPoint): String = buildString {
        append("Frequência ${mhz(point.frequencyHz)} MHz. ")
        append("ROE ${swr(point.swr)}. ")
        append("Resistência ${ohms(point.resistanceOhm)}. ")
        append("Reatância módulo ${ohms(point.reactanceMagnitudeOhm)}. ")
        append("Impedância módulo ${ohms(point.impedanceMagnitudeOhm)}.")
    }
}
