package br.org.antennalab.device.sark100

import br.org.antennalab.device.api.Analyzer
import br.org.antennalab.device.api.DeviceException
import br.org.antennalab.device.api.DeviceNotIdentifiedException
import br.org.antennalab.device.api.ProtocolException
import br.org.antennalab.device.api.ScanException
import br.org.antennalab.device.api.SweepResult
import br.org.antennalab.device.api.Transport
import br.org.antennalab.device.api.TransportException
import br.org.antennalab.device.api.TransportTimeoutException
import br.org.antennalab.domain.DeviceCapabilities
import br.org.antennalab.domain.DeviceInfo
import br.org.antennalab.domain.SweepPoint
import br.org.antennalab.domain.SweepRequest
import br.org.antennalab.protocol.sark100.ProtocolPoint
import br.org.antennalab.protocol.sark100.ResponseLine
import br.org.antennalab.protocol.sark100.Sark100Protocol
import br.org.antennalab.protocol.sark100.ScanStreamParser
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Driver do MINI60S (protocolo PC Link do SARK100).
 *
 * Limites conhecidos e respeitados:
 * - Varredura por início/fim/passo (sem quantidade de pontos).
 * - Sem identificação pelo aparelho: a "identificação" lê o banner e testa `imp`.
 * - Sem sinal de reatância, sem S11 complexo, sem S21, sem calibração pelo app.
 * - O modo PC Link é colocado manualmente no aparelho.
 * - Nenhum comando desconhecido é enviado.
 */
class Sark100Analyzer(
    private val transport: Transport,
    private val identifyTimeoutMs: Long = 1_500,
    private val commandTimeoutMs: Long = 3_000,
    private val pointTimeoutMs: Long = 4_000,
    private val simulated: Boolean = false,
    private val extraDeviceInfo: DeviceInfo = DeviceInfo(),
) : Analyzer {

    override val capabilities: DeviceCapabilities = DeviceCapabilities()

    private var currentInfo: DeviceInfo = extraDeviceInfo.copy(simulated = simulated)

    override val info: DeviceInfo get() = currentInfo

    private val cancelled = AtomicBoolean(false)

    override fun identify(): DeviceInfo {
        if (!transport.isOpen) transport.open(Sark100Protocol.BAUD_RATE)

        // Lê o banner e o prompt, se existirem. Ausência de banner não é erro.
        // Não descarta o buffer antes: o banner pode ter chegado ao entrar no PC Link.
        val bannerText = try {
            transport.readAvailable(identifyTimeoutMs)
        } catch (exc: TransportException) {
            throw exc
        }
        val banner = bannerText.lines()
            .map { normalizeLine(it) }
            .filter { it.isNotEmpty() && !isModuleNoise(it) }
            .joinToString(" ")
            .take(200)

        // Teste de protocolo somente leitura: `imp` mede uma vez, sem alterar frequência/estado.
        val imp = Sark100Protocol.commandBytes(Sark100Protocol.impCommand())
        transport.write(imp)
        val deadline = System.currentTimeMillis() + commandTimeoutMs
        var probePoint: ProtocolPoint? = null
        var errorText: String? = null
        var resends = 0
        while (System.currentTimeMillis() < deadline) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1)
            val line = transport.readLine(remaining) ?: break
            val normalized = normalizeLine(line)
            if (normalized.isEmpty()) continue
            when (val classified = Sark100Protocol.classify(normalized)) {
                is ResponseLine.Point -> {
                    probePoint = classified.point
                    break
                }
                is ResponseLine.Error -> {
                    errorText = classified.text
                    break
                }
                is ResponseLine.UnknownCommand -> {
                    if (isModuleNoise(classified.text) && resends < 2) {
                        // Ruído do Bluetooth integrado do MINI60S: ele envia "+CONNECTED" ao UART do analisador
                        // quando o celular conecta, e o analisador responde
                        // "Command <+CONNECTED> not found". Reenvia o `imp` e continua lendo.
                        resends++
                        resendImp(imp)
                        continue
                    }
                    errorText = classified.text
                    break
                }
                is ResponseLine.Prompt -> {
                    // O prompt pode ser o fim de uma resposta anterior (ruído). Se o `imp`
                    // ainda não teve resposta, reenvia e continua até o tempo limite.
                    if (resends < 2) {
                        resends++
                        resendImp(imp)
                        continue
                    }
                    break
                }
                else -> {}
            }
        }
        if (probePoint == null) {
            throw DeviceNotIdentifiedException(
                "O equipamento não respondeu ao teste de protocolo do MINI60S/SARK100" +
                    (errorText?.let { ": $it" } ?: ". Verifique o modo PC Link no aparelho."),
            )
        }

        val model = if (banner.isNotBlank()) "MINI60S/SARK100 (PC Link)" else "MINI60S/SARK100 (PC Link)"
        currentInfo = extraDeviceInfo.copy(
            model = model,
            banner = banner,
            firmware = "não informado pelo protocolo",
            identified = true,
            simulated = simulated,
        )
        return currentInfo
    }

    /** Remove os prompts ">>" que podem vir juntos na mesma linha. */
    private fun normalizeLine(raw: String): String =
        raw.trim()
            .removePrefix(Sark100Protocol.PROMPT)
            .removeSuffix(Sark100Protocol.PROMPT)
            .trim()

    /**
     * Ruído de conexão que o Bluetooth integrado do MINI60S envia ao UART do analisador
     * quando o celular conecta. O analisador responde "Command <+CONNECTED> not found".
     */
    private fun isModuleNoise(text: String): Boolean {
        val lower = text.lowercase()
        return lower == "connected" || lower == "+connected" ||
            lower == "disconnected" || lower == "+disconnected" ||
            lower.contains("command <+connected") || lower.contains("command <connected") ||
            lower.contains("command <+disconnected") || lower.contains("command <disconnected")
    }

    private fun resendImp(command: ByteArray) {
        try {
            Thread.sleep(120)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        transport.drain()
        transport.write(command)
    }

    override fun scan(
        request: SweepRequest,
        onPoint: (SweepPoint) -> Unit,
        isCancelled: () -> Boolean,
    ): SweepResult {
        request.validate(capabilities.minFrequencyHz, capabilities.maxFrequencyHz)
        if (!transport.isOpen) transport.open(Sark100Protocol.BAUD_RATE)
        cancelled.set(false)
        transport.drain()

        val command = Sark100Protocol.scanCommand(request.startHz, request.endHz, request.stepHz)
        transport.write(Sark100Protocol.commandBytes(command))

        val parser = ScanStreamParser()
        val points = ArrayList<SweepPoint>(request.expectedPoints())
        val startTime = System.currentTimeMillis()
        val hardDeadlineMs = 10_000L + (request.estimatedDurationSeconds() * 5_000).toLong()

        while (true) {
            if (isCancelled()) {
                cancelled.set(true)
                return SweepResult(
                    request = request,
                    points = points,
                    completed = false,
                    errorMessage = "Varredura interrompida pelo usuário. O aparelho pode continuar " +
                        "a varredura até o fim.",
                    simulated = simulated,
                    device = currentInfo,
                )
            }
            if (System.currentTimeMillis() - startTime > hardDeadlineMs) {
                throw ScanException("Tempo total da varredura esgotado. Pontos recebidos: ${points.size}.")
            }

            val line = try {
                transport.readLine(pointTimeoutMs)
            } catch (exc: TransportException) {
                throw exc
            }
            if (line == null) {
                // O prompt final chega logo após End. Se não houve End e o aparelho ficou
                // em silêncio, é timeout de protocolo.
                throw ScanException(
                    "Tempo esgotado esperando dados da varredura. " +
                        "Pontos recebidos: ${points.size} de ${request.expectedPoints()}.",
                )
            }
            // Eco do comando (alguns adaptadores seriais devolvem o comando enviado).
            val trimmed = line.trim()
            if (trimmed == command || trimmed == Sark100Protocol.impCommand()) continue

            when (val event = parser.feed(line)) {
                ScanStreamParser.Event.Ignored -> {}
                ScanStreamParser.Event.Started -> {}
                is ScanStreamParser.Event.Point -> {
                    val index = points.size
                    val frequencyHz = request.startHz + index.toLong() * request.stepHz
                    val point = SweepPoint(
                        index = index,
                        frequencyHz = frequencyHz,
                        swr = event.point.swr,
                        resistanceOhm = event.point.resistanceOhm,
                        reactanceMagnitudeOhm = event.point.reactanceMagnitudeOhm,
                        impedanceMagnitudeOhm = event.point.impedanceMagnitudeOhm,
                    )
                    points.add(point)
                    onPoint(point)
                    if (points.size > request.expectedPoints() + 2) {
                        throw ProtocolException(
                            "O aparelho enviou mais pontos do que o esperado (${points.size} > " +
                                "${request.expectedPoints()}).",
                        )
                    }
                }
                ScanStreamParser.Event.Finished -> {
                    if (points.isEmpty()) {
                        throw ScanException("A varredura terminou sem pontos.")
                    }
                    val expected = request.expectedPoints()
                    if (points.size != expected) {
                        throw ScanException(
                            "Quantidade de pontos divergente: recebidos ${points.size}, " +
                                "esperados $expected.",
                        )
                    }
                    return SweepResult(
                        request = request,
                        points = points,
                        completed = true,
                        simulated = simulated,
                        device = currentInfo,
                    )
                }
                is ScanStreamParser.Event.Failure -> {
                    val message = when (event.kind) {
                        ScanStreamParser.FailureKind.ERROR_RESPONSE ->
                            "O aparelho respondeu com erro: ${event.message}"
                        ScanStreamParser.FailureKind.UNKNOWN_COMMAND ->
                            "Comando não reconhecido pelo aparelho: ${event.message}"
                        ScanStreamParser.FailureKind.MALFORMED_LINE ->
                            "Resposta inesperada do aparelho: ${event.message}"
                        ScanStreamParser.FailureKind.UNEXPECTED_END ->
                            "Fim de varredura sem início (End sem Start)."
                        ScanStreamParser.FailureKind.UNEXPECTED_START ->
                            "Novo início de varredura no meio de outra."
                    }
                    throw ScanException(message)
                }
            }
        }
    }

    override fun measureAt(frequencyHz: Long): SweepPoint {
        require(frequencyHz in capabilities.minFrequencyHz..capabilities.maxFrequencyHz) {
            "A frequência deve ficar entre 1 e 60 MHz."
        }
        if (!transport.isOpen) transport.open(Sark100Protocol.BAUD_RATE)
        transport.drain()

        transport.write(Sark100Protocol.commandBytes(Sark100Protocol.freqCommand(frequencyHz)))
        val freqReply = readUntilPrompt(commandTimeoutMs)
        if (freqReply.any { it is ResponseLine.Error }) {
            val text = freqReply.filterIsInstance<ResponseLine.Error>().first().text
            throw DeviceException("O aparelho recusou a frequência: $text")
        }

        transport.write(Sark100Protocol.commandBytes(Sark100Protocol.impCommand()))
        val deadline = System.currentTimeMillis() + commandTimeoutMs
        while (System.currentTimeMillis() < deadline) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1)
            val line = transport.readLine(remaining) ?: break
            when (val classified = Sark100Protocol.classify(line)) {
                is ResponseLine.Point -> return SweepPoint(
                    index = 0,
                    frequencyHz = frequencyHz,
                    swr = classified.point.swr,
                    resistanceOhm = classified.point.resistanceOhm,
                    reactanceMagnitudeOhm = classified.point.reactanceMagnitudeOhm,
                    impedanceMagnitudeOhm = classified.point.impedanceMagnitudeOhm,
                )
                is ResponseLine.Error -> throw DeviceException("O aparelho respondeu com erro: ${classified.text}")
                is ResponseLine.UnknownCommand -> throw DeviceException(classified.text)
                is ResponseLine.Prompt -> break
                else -> {}
            }
        }
        throw ProtocolException("O aparelho não respondeu à medição em ${frequencyHz} Hz.")
    }

    private fun readUntilPrompt(timeoutMs: Long): List<ResponseLine> {
        val result = ArrayList<ResponseLine>()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1)
            val line = transport.readLine(remaining) ?: break
            val classified = Sark100Protocol.classify(line)
            if (classified is ResponseLine.Prompt) break
            if (classified !is ResponseLine.Blank) result.add(classified)
        }
        return result
    }

    override fun close() {
        try {
            transport.close()
        } catch (_: TransportException) {
        }
    }
}
