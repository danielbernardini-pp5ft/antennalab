package br.org.antennalab.assistant

import br.org.antennalab.domain.Formatting
import br.org.antennalab.domain.SweepPoint

/**
 * Passos do assistente de calibração.
 * O MINI60S/SARK100 não tem comando de calibração no PC Link: a calibração é feita no
 * menu do próprio aparelho com cargas de referência. O assistente orienta e confere.
 */
enum class CalibrationStep(val number: Int) {
    QUANDO_CALIBRAR(1),
    CARGAS(2),
    ENTRAR_NO_MENU(3),
    FAZER_PASSOS(4),
    SAIR_E_CONFERIR(5),
    CONFERENCIA(6),
    CONCLUIDO(7);

    companion object {
        val TOTAL: Int get() = values().size
        fun fromNumber(number: Int): CalibrationStep =
            values().firstOrNull { it.number == number } ?: QUANDO_CALIBRAR
    }
}

/** Resultado da conferência aproximada com uma carga de 50 Ω. */
data class LoadCheckResult(
    val point: SweepPoint,
    val withinExpectedRange: Boolean,
    val verdict: String,
)

object CalibrationAssistant {
    const val REFERENCE_LOAD_OHM = 50
    const val REFERENCE_RESISTANCE_MIN_OHM = 45
    const val REFERENCE_RESISTANCE_MAX_OHM = 55
    const val REFERENCE_SWR_MAX = 1.20

    fun next(step: CalibrationStep): CalibrationStep = when (step) {
        CalibrationStep.QUANDO_CALIBRAR -> CalibrationStep.CARGAS
        CalibrationStep.CARGAS -> CalibrationStep.ENTRAR_NO_MENU
        CalibrationStep.ENTRAR_NO_MENU -> CalibrationStep.FAZER_PASSOS
        CalibrationStep.FAZER_PASSOS -> CalibrationStep.SAIR_E_CONFERIR
        CalibrationStep.SAIR_E_CONFERIR -> CalibrationStep.CONFERENCIA
        CalibrationStep.CONFERENCIA -> CalibrationStep.CONCLUIDO
        CalibrationStep.CONCLUIDO -> CalibrationStep.CONCLUIDO
    }

    fun previous(step: CalibrationStep): CalibrationStep? = when (step) {
        CalibrationStep.QUANDO_CALIBRAR -> null
        CalibrationStep.CARGAS -> CalibrationStep.QUANDO_CALIBRAR
        CalibrationStep.ENTRAR_NO_MENU -> CalibrationStep.CARGAS
        CalibrationStep.FAZER_PASSOS -> CalibrationStep.ENTRAR_NO_MENU
        CalibrationStep.SAIR_E_CONFERIR -> CalibrationStep.FAZER_PASSOS
        CalibrationStep.CONFERENCIA -> CalibrationStep.SAIR_E_CONFERIR
        CalibrationStep.CONCLUIDO -> CalibrationStep.CONFERENCIA
    }

    fun title(step: CalibrationStep): String = when (step) {
        CalibrationStep.QUANDO_CALIBRAR -> "Quando calibrar o MINI60S"
        CalibrationStep.CARGAS -> "Separe as cargas de referência"
        CalibrationStep.ENTRAR_NO_MENU -> "Entre no menu de calibração do MINI60S"
        CalibrationStep.FAZER_PASSOS -> "Siga as cargas pedidas pelo LCD"
        CalibrationStep.SAIR_E_CONFERIR -> "Saia do menu e teste a calibração"
        CalibrationStep.CONFERENCIA -> "Confira com uma carga de 50 Ω (opcional)"
        CalibrationStep.CONCLUIDO -> "Calibração concluída — resumo"
    }

    /** Texto resumido da medição de um ponto. */
    fun describe(point: SweepPoint): String = buildString {
        append("Frequência ${Formatting.mhz(point.frequencyHz)} MHz. ")
        append("ROE ${Formatting.swr(point.swr)}. ")
        append("Resistência ${Formatting.ohms(point.resistanceOhm)}. ")
        append("Reatância módulo ${Formatting.ohms(point.reactanceMagnitudeOhm)}. ")
        append("Impedância módulo ${Formatting.ohms(point.impedanceMagnitudeOhm)}.")
    }

    /**
     * Avalia uma medição feita com a carga de 50 Ω conectada na saída de antena.
     * É uma verificação aproximada: ROE até 1.20 e resistência entre 45 e 55 Ω.
     */
    fun evaluate50OhmLoad(point: SweepPoint): LoadCheckResult {
        val reasons = ArrayList<String>()
        if (point.swr > REFERENCE_SWR_MAX) {
            reasons.add("ROE acima de 1.20 (medido ${Formatting.swr(point.swr)})")
        }
        if (point.resistanceOhm < REFERENCE_RESISTANCE_MIN_OHM ||
            point.resistanceOhm > REFERENCE_RESISTANCE_MAX_OHM
        ) {
            reasons.add(
                "resistência fora da faixa de $REFERENCE_RESISTANCE_MIN_OHM a " +
                    "$REFERENCE_RESISTANCE_MAX_OHM Ω (medida ${Formatting.ohms(point.resistanceOhm)})",
            )
        }
        val within = reasons.isEmpty()
        val verdict = if (within) {
            "Dentro do esperado para uma carga de 50 Ω (verificação aproximada)."
        } else {
            "Fora do esperado para uma carga de 50 Ω: ${reasons.joinToString("; ")}. " +
                "Confira se a carga é de 50 Ω, se o conector está firme e se o MINI60S precisa de calibração."
        }
        return LoadCheckResult(point, within, verdict)
    }
}
