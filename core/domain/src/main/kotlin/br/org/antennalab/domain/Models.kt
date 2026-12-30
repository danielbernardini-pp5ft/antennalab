package br.org.antennalab.domain

import kotlin.math.ceil

const val SCHEMA_VERSION = 1

/** Faixa mínima e máxima do MINI60S (1 a 60 MHz). */
const val MINI60S_MIN_HZ = 1_000_000L
const val MINI60S_MAX_HZ = 60_000_000L

/** Tempo estimado por ponto observado em relato público com MINI60S. */
const val ESTIMATED_SECONDS_PER_POINT = 0.13

/**
 * Uma varredura do MINI60S é definida por início, fim e passo.
 * O firmware do SARK100 repete o laço enquanto frequência < fim (limite final exclusivo),
 * por isso o número de pontos é calculado, não informado pelo aparelho.
 */
data class SweepRequest(
    val startHz: Long,
    val endHz: Long,
    val stepHz: Long,
) {
    fun validate(minHz: Long = MINI60S_MIN_HZ, maxHz: Long = MINI60S_MAX_HZ) {
        require(startHz in minHz..maxHz) { "A frequência inicial deve ficar entre 1 e 60 MHz." }
        require(endHz in minHz..maxHz) { "A frequência final deve ficar entre 1 e 60 MHz." }
        require(endHz > startHz) { "A frequência final deve ser maior que a inicial." }
        require(stepHz > 0) { "O passo deve ser maior que zero." }
        require(expectedPoints() <= 100_000) { "Faixa e passo geram pontos demais." }
    }

    /** Quantidade de pontos: ceil((fim - início) / passo), porque o limite final é exclusivo. */
    fun expectedPoints(): Int {
        if (endHz <= startHz || stepHz <= 0) return 0
        return ceil((endHz - startHz).toDouble() / stepHz.toDouble()).toInt()
    }

    fun estimatedDurationSeconds(): Double = expectedPoints() * ESTIMATED_SECONDS_PER_POINT
}

data class SweepPoint(
    val index: Int,
    val frequencyHz: Long,
    val swr: Double,
    val resistanceOhm: Int,
    /** Módulo da reatância. O protocolo do MINI60S não informa o sinal. */
    val reactanceMagnitudeOhm: Int,
    val impedanceMagnitudeOhm: Int,
)

data class DeviceInfo(
    val model: String = "não identificado",
    val banner: String = "",
    val firmware: String = "não informado",
    val usbVid: Int? = null,
    val usbPid: Int? = null,
    val usbChip: String? = null,
    /** Nome do dispositivo Bluetooth pareado, quando a conexão é feita por SPP. */
    val bluetoothName: String? = null,
    val identified: Boolean = false,
    val simulated: Boolean = false,
)

data class DeviceCapabilities(
    val pointCountSweep: Boolean = false,
    val complexReactanceSign: Boolean = false,
    val s21: Boolean = false,
    val calibrationCapable: Boolean = false,
    val battery: Boolean = false,
    val minFrequencyHz: Long = MINI60S_MIN_HZ,
    val maxFrequencyHz: Long = MINI60S_MAX_HZ,
    val needsManualPcLink: Boolean = true,
    val recommendedBaud: Int = 57_600,
    val maxReasonablePoints: Int = 4000,
)

data class Marker(
    val id: String,
    val name: String,
    val frequencyHz: Long,
    val note: String = "",
)

data class BandwidthRegion(
    val startHz: Long,
    val endHz: Long,
    /** Verdadeiro quando a região toca o início ou o fim da varredura. */
    val limitedByRange: Boolean,
) {
    val widthHz: Long get() = endHz - startHz
}

data class AnalysisResult(
    val resonanceHz: Long?,
    val minSwr: Double?,
    val resonanceIndex: Int?,
    val bandwidth: BandwidthRegion?,
    val swrLimit: Double,
    val returnLossAtResonanceDb: Double?,
    val message: String = "",
)

data class Measurement(
    val id: String,
    val timestampEpochMs: Long,
    val device: DeviceInfo,
    val request: SweepRequest,
    val points: List<SweepPoint>,
    val markers: List<Marker> = emptyList(),
    val notes: String = "",
    val simulated: Boolean = false,
    val completed: Boolean = true,
)

class DataError(message: String) : Exception(message)
