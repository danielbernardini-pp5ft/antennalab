package br.org.antennalab.transport

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import br.org.antennalab.device.api.TransportException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Acesso ao Bluetooth clássico do Android (perfil SPP) para o MINI60S/SARK100
 * com Bluetooth integrado ao aparelho.
 *
 * O pareamento é feito pelo usuário nas configurações do Android; este código apenas
 * lista os dispositivos já pareados e abre o socket SPP. Não coleta o endereço MAC.
 */
object AndroidBluetooth {

    /** UUID padrão do Serial Port Profile (SPP). */
    val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private const val CONNECT_TIMEOUT_MS = 15_000L

    fun adapter(context: Context): BluetoothAdapter? =
        try {
            (context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
        } catch (_: Exception) {
            null
        }

    /** No Android 12+ é preciso pedir BLUETOOTH_CONNECT em tempo de execução. */
    fun hasConnectPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun isEnabled(context: Context): Boolean =
        try {
            adapter(context)?.isEnabled == true
        } catch (_: Exception) {
            false
        }

    /** Dispositivos já pareados no Android. Requer a permissão BLUETOOTH_CONNECT no Android 12+. */
    fun bondedDevices(context: Context): List<BluetoothDevice> {
        if (!hasConnectPermission(context)) {
            throw SecurityException(
                "Permissão Bluetooth negada. Permita o acesso a dispositivos próximos para o AntennaLab " +
                    "nas configurações do Android.",
            )
        }
        val current = adapter(context) ?: return emptyList()
        return try {
            current.bondedDevices?.toList() ?: emptyList()
        } catch (exc: SecurityException) {
            throw exc
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Nome do dispositivo para a tela. O endereço MAC não é mostrado nem enviado. */
    fun displayName(device: BluetoothDevice): String {
        val name = try {
            device.name
        } catch (_: Exception) {
            null
        }
        return name?.trim()?.takeIf { it.isNotEmpty() } ?: "dispositivo Bluetooth sem nome"
    }

    /**
     * Transporte SPP para um dispositivo já pareado. A conexão RFCOMM só acontece
     * quando o analisador chamar open() (na thread de fundo do LabController).
     */
    fun transportFor(device: BluetoothDevice): BluetoothSppTransport =
        BluetoothSppTransport(
            openSockets = {
                val sockets = ArrayList<SppSocket>()
                fun add(create: () -> BluetoothSocket) {
                    val socket = try {
                        create()
                    } catch (exc: SecurityException) {
                        throw TransportException(
                            "Permissão Bluetooth negada. Permita o acesso a dispositivos próximos para o AntennaLab " +
                                "nas configurações do Android.",
                            exc,
                        )
                    } catch (_: Exception) {
                        return
                    }
                    sockets += wrapSocket(socket)
                }
                // 1) SPP seguro (UUID padrão). 2) SPP sem autenticação: ajuda quando o pareamento não usa PIN.
                // 3) Canal RFCOMM 1: aparelhos SPP antigos (como o Bluetooth integrado do MINI60S) que não respondem ao SDP.
                add { device.createRfcommSocketToServiceRecord(SPP_UUID) }
                add { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) }
                add { rfcommChannelOne(device) ?: throw IllegalStateException("canal RFCOMM 1 indisponível") }
                sockets
            },
            connectTimeoutMs = CONNECT_TIMEOUT_MS,
        )

    private fun wrapSocket(socket: BluetoothSocket): SppSocket = object : SppSocket {
        override fun connect() {
            try {
                socket.connect()
            } catch (exc: Exception) {
                try {
                    socket.close()
                } catch (_: Exception) {
                }
                throw exc
            }
        }

        override fun close() {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }

        override val input: InputStream get() = socket.inputStream
        override val output: OutputStream get() = socket.outputStream
    }

    /**
     * Fallback para aparelhos SPP sem SDP. O método não faz parte do SDK público; se não existir
     * ou for bloqueado no aparelho, retorna null e o fallback é ignorado.
     */
    private fun rfcommChannelOne(device: BluetoothDevice): BluetoothSocket? = try {
        val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        method.invoke(device, 1) as? BluetoothSocket
    } catch (_: Throwable) {
        null
    }

    /** Dados técnicos do transporte Bluetooth para o relatório de diagnóstico (sem MAC e sem nome). */
    fun diagnosticsSnapshot(): Map<String, String> = linkedMapOf(
        "transporte" to "Bluetooth (SPP/RFCOMM)",
        "perfil_spp" to SPP_UUID.toString(),
        "pareado" to "sim (lista de dispositivos pareados do Android)",
        "baud_uart" to "57600 8N1 no UART do analisador; o SPP não usa baud",
        "timeouts_ms" to "conexão 15000 (total das tentativas), identificação 1500, comando 3000, ponto 4000",
        "metodos" to "SPP seguro, SPP sem autenticação, canal RFCOMM 1 (quando disponível)",
        "endereco_mac" to "não coletado",
    )
}
