package br.org.antennalab.device.api

import br.org.antennalab.domain.DeviceCapabilities
import br.org.antennalab.domain.DeviceInfo
import br.org.antennalab.domain.SweepPoint
import br.org.antennalab.domain.SweepRequest

open class AntennaLabException(message: String, cause: Throwable? = null) : Exception(message, cause)

open class TransportException(message: String, cause: Throwable? = null) : AntennaLabException(message, cause)

class TransportTimeoutException(message: String) : TransportException(message)

class TransportClosedException(message: String) : TransportException(message)

open class DeviceException(message: String, cause: Throwable? = null) : AntennaLabException(message, cause)

class DeviceNotIdentifiedException(message: String, cause: Throwable? = null) : DeviceException(message, cause)

class ProtocolException(message: String, cause: Throwable? = null) : DeviceException(message, cause)

class ScanException(message: String, cause: Throwable? = null) : DeviceException(message, cause)

/**
 * Transporte de bytes com o equipamento. Implementações: USB serial (Android) e simulador.
 * A leitura é por linha, porque o protocolo do MINI60S é texto com CR/LF.
 */
interface Transport {
    val isOpen: Boolean

    /** Abre a porta com o Baud informado (padrão 57600, 8N1). */
    fun open(baudRate: Int = 57_600)

    fun close()

    fun write(data: ByteArray)

    /** Lê uma linha completa. Devolve null se o tempo esgotar sem linha completa. */
    fun readLine(timeoutMs: Long): String?

    /** Lê tudo o que estiver disponível até o tempo esgotar (para o banner). */
    fun readAvailable(timeoutMs: Long): String

    fun drain()
}

/** Resultado de uma varredura. */
data class SweepResult(
    val request: SweepRequest,
    val points: List<SweepPoint>,
    val completed: Boolean,
    val errorMessage: String? = null,
    val simulated: Boolean = false,
    val device: DeviceInfo = DeviceInfo(),
)

/**
 * Interface de um analisador de antenas. O driver MINI60S e o simulador a implementam.
 * Novos analisadores entram por novos módulos que implementam esta interface.
 */
interface Analyzer {
    val capabilities: DeviceCapabilities
    val info: DeviceInfo

    /**
     * Identificação somente leitura: lê o banner (se houver) e testa o comando `imp`.
     * Não altera frequência nem estado do equipamento.
     */
    fun identify(): DeviceInfo

    /**
     * Executa uma varredura. [onPoint] é chamado a cada ponto, na thread chamadora.
     * [isCancelled] é consultado entre linhas; se ficar verdadeiro, interrompe a leitura.
     */
    fun scan(
        request: SweepRequest,
        onPoint: (SweepPoint) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): SweepResult

    /** Mede um único ponto: envia `freq` e `imp`. Altera a frequência atual do aparelho. */
    fun measureAt(frequencyHz: Long): SweepPoint

    fun close()
}
