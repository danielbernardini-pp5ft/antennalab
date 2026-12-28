package br.org.antennalab.protocol.sark100

/**
 * Máquina de estados para interpretar a resposta de `scan`.
 *
 * Formato esperado:
 *   Start
 *   {SWR},{R},{X},{Z}
 *   ...
 *   End
 *
 * Linhas de eco, prompt e linhas em branco são ignoradas.
 * Linha com erro, linha malformada, `End` sem `Start` ou dados fora de ordem
 * produzem evento de erro.
 */
class ScanStreamParser {

    sealed class Event {
        data object Started : Event()
        data class Point(val point: ProtocolPoint) : Event()
        data object Finished : Event()
        data class Failure(val kind: FailureKind, val message: String) : Event()
        data object Ignored : Event()
    }

    enum class FailureKind { ERROR_RESPONSE, MALFORMED_LINE, UNEXPECTED_END, UNKNOWN_COMMAND, UNEXPECTED_START }

    private var state = State.IDLE
    private var pointsReceived = 0

    private enum class State { IDLE, IN_SCAN, DONE }

    val isScanning: Boolean get() = state == State.IN_SCAN
    val isDone: Boolean get() = state == State.DONE

    fun reset() {
        state = State.IDLE
        pointsReceived = 0
    }

    fun feed(rawLine: String): Event {
        val line = rawLine.trim()
        if (line.isEmpty() || line == Sark100Protocol.PROMPT) return Event.Ignored
        if (state == State.DONE) return Event.Ignored

        when (val classified = Sark100Protocol.classify(line)) {
            ResponseLine.Blank, ResponseLine.Prompt, ResponseLine.Ok -> return Event.Ignored
            is ResponseLine.UnknownCommand ->
                return Event.Failure(FailureKind.UNKNOWN_COMMAND, classified.text)
            is ResponseLine.Error ->
                return Event.Failure(FailureKind.ERROR_RESPONSE, classified.text)
            is ResponseLine.Start -> {
                if (state == State.IN_SCAN) {
                    return Event.Failure(FailureKind.UNEXPECTED_START, "Recebido Start no meio da varredura.")
                }
                state = State.IN_SCAN
                pointsReceived = 0
                return Event.Started
            }
            is ResponseLine.End -> {
                if (state != State.IN_SCAN) {
                    return Event.Failure(FailureKind.UNEXPECTED_END, "Recebido End sem Start.")
                }
                state = State.DONE
                return Event.Finished
            }
            is ResponseLine.Point -> {
                if (state != State.IN_SCAN) {
                    // Ainda aceita dados antes de Start? Não: ordem inválida.
                    return Event.Failure(
                        FailureKind.MALFORMED_LINE,
                        "Ponto recebido fora de uma varredura: ${classified.point}",
                    )
                }
                pointsReceived++
                return Event.Point(classified.point)
            }
            is ResponseLine.Other -> {
                if (state == State.IN_SCAN) {
                    return Event.Failure(
                        FailureKind.MALFORMED_LINE,
                        "Linha inesperada: ${classified.text.take(120)}",
                    )
                }
                // Eco do comando enviado ou boas-vindas são ignorados.
                return Event.Ignored
            }
        }
    }
}
