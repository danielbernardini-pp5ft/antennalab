package br.org.antennalab.protocol.sark100

/**
 * Protocolo PC Link do SARK100/MINI60S.
 *
 * Fontes: manual SARK100 v0.5 (Appendix I) e firmware EA4FRB (pclink.c).
 * Comandos em texto ASCII, minúsculos, terminados em CR LF.
 * O aparelho precisa estar no modo PC Link (SET > PC Link > DOWN), colocado manualmente.
 */
object Sark100Protocol {
    const val BAUD_RATE = 57_600
    const val LINE_END = "\r\n"
    const val PROMPT = ">>"
    const val START_MARKER = "Start"
    const val END_MARKER = "End"

    fun scanCommand(startHz: Long, endHz: Long, stepHz: Long): String {
        require(startHz > 0 && endHz > startHz && stepHz > 0) {
            "Parâmetros de varredura inválidos."
        }
        return "scan $startHz $endHz $stepHz"
    }

    fun scanRawCommand(startHz: Long, endHz: Long, stepHz: Long): String {
        require(startHz > 0 && endHz > startHz && stepHz > 0) {
            "Parâmetros de varredura inválidos."
        }
        return "scanr $startHz $endHz $stepHz"
    }

    fun impCommand(): String = "imp"

    fun freqCommand(frequencyHz: Long): String {
        require(frequencyHz > 0) { "Frequência inválida." }
        return "freq $frequencyHz"
    }

    fun onCommand(): String = "on"

    fun offCommand(): String = "off"

    fun commandBytes(command: String): ByteArray = (command + LINE_END).toByteArray(Charsets.US_ASCII)

    /** Classifica uma linha recebida do aparelho. */
    fun classify(rawLine: String): ResponseLine {
        val line = rawLine.trim()
        if (line.isEmpty()) return ResponseLine.Blank
        if (line == PROMPT) return ResponseLine.Prompt
        if (line == START_MARKER) return ResponseLine.Start
        if (line == END_MARKER) return ResponseLine.End
        if (line == "OK") return ResponseLine.Ok
        if (line.startsWith("Error", ignoreCase = true)) {
            return ResponseLine.Error(line)
        }
        val cmdNotFound = Regex("^Command\\s*<.*>\\s*not found$", RegexOption.IGNORE_CASE)
        if (cmdNotFound.matches(line)) return ResponseLine.UnknownCommand(line)
        parsePoint(line)?.let { return ResponseLine.Point(it) }
        return ResponseLine.Other(line)
    }

    /** Interpreta uma linha "SWR,R,X,Z". Devolve null se a linha não for válida. */
    fun parsePoint(rawLine: String): ProtocolPoint? {
        val line = rawLine.trim()
        if (line.isEmpty()) return null
        val fields = line.split(',')
        if (fields.size != 4) return null
        val swr = parseSwr(fields[0]) ?: return null
        val r = parseIntField(fields[1]) ?: return null
        val x = parseIntField(fields[2]) ?: return null
        val z = parseIntField(fields[3]) ?: return null
        return ProtocolPoint(swr, r, x, z)
    }

    /**
     * Aceita "1.27" ou "1,27". A ROE do firmware vai de 1,00 a 9,99.
     * Valores fora disso são tratados como resposta inválida.
     */
    fun parseSwr(field: String): Double? {
        val text = field.trim().replace(',', '.')
        if (text.isEmpty()) return null
        if (!Regex("^[0-9]{1,3}(\\.[0-9]{1,2})?$").matches(text)) return null
        val value = text.toDoubleOrNull() ?: return null
        if (value.isNaN() || value < 1.0 || value > 9.99) return null
        return value
    }

    private fun parseIntField(field: String): Int? {
        val text = field.trim()
        if (!Regex("^[0-9]{1,5}$").matches(text)) return null
        return text.toIntOrNull()
    }

    /** Linha de boas-vindas do firmware SARK100: "SARK SWR Analyzer V05". */
    fun isWelcomeLine(rawLine: String): Boolean {
        val line = rawLine.trim()
        return line.contains("SWR Analyzer", ignoreCase = true)
    }
}

data class ProtocolPoint(
    val swr: Double,
    val resistanceOhm: Int,
    val reactanceMagnitudeOhm: Int,
    val impedanceMagnitudeOhm: Int,
)

sealed class ResponseLine {
    data object Blank : ResponseLine()
    data object Prompt : ResponseLine()
    data object Start : ResponseLine()
    data object End : ResponseLine()
    data object Ok : ResponseLine()
    data class Error(val text: String) : ResponseLine()
    data class UnknownCommand(val text: String) : ResponseLine()
    data class Point(val point: ProtocolPoint) : ResponseLine()
    data class Other(val text: String) : ResponseLine()
}
