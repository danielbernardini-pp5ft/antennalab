package br.org.antennalab

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Handler
import android.os.Looper
import br.org.antennalab.data.MeasurementCodec
import br.org.antennalab.device.api.Analyzer
import br.org.antennalab.device.api.SweepResult
import br.org.antennalab.device.sark100.Sark100Analyzer
import br.org.antennalab.device.simulator.SimulatorConfig
import br.org.antennalab.device.simulator.SimulatedSark100Transport
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.domain.DeviceInfo
import br.org.antennalab.domain.Measurement
import br.org.antennalab.domain.SweepPoint
import br.org.antennalab.domain.SweepRequest
import br.org.antennalab.transport.AndroidBluetooth
import br.org.antennalab.transport.LoggingTransport
import br.org.antennalab.transport.UsbDiagnostics
import br.org.antennalab.transport.UsbSerialTransport
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Controlador da aplicação: mantém a conexão atual e executa varreduras fora da thread da interface.
 * Não conhece detalhes de protocolo (isso fica no driver) nem de telas.
 */
class LabController(private val app: AntennaLabApp) {

    private val main = Handler(Looper.getMainLooper())
    private val cancelFlag = AtomicBoolean(false)

    @Volatile
    var analyzer: Analyzer? = null
        private set

    @Volatile
    var info: DeviceInfo? = null
        private set

    @Volatile
    var connectionDescription: String = ""
        private set

    @Volatile
    var isSimulated: Boolean = false
        private set

    @Volatile
    var isBluetooth: Boolean = false
        private set

    @Volatile
    var sweepRunning: Boolean = false
        private set

    val isConnected: Boolean get() = analyzer != null

    fun connectSimulator(onDone: (DeviceInfo?, String?) -> Unit) {
        Thread {
            val config = SimulatorConfig()
            val transport = LoggingTransport(SimulatedSark100Transport(config)) { cmd, resp, ms ->
                app.diagnostics.protocol(cmd, resp, ms, "simulado")
            }
            val candidate = Sark100Analyzer(
                transport = transport,
                identifyTimeoutMs = 0,
                commandTimeoutMs = 1_000,
                pointTimeoutMs = 1_000,
                simulated = true,
                extraDeviceInfo = DeviceInfo(
                    model = "MINI60S (simulador)",
                    banner = "SIMULADOR: SARK SWR Analyzer V05",
                    firmware = "simulador",
                ),
            )
            app.diagnostics.simulated = true
            app.diagnostics.usbSnapshot = mapOf("modo" to "simulador (sem hardware)",
                "descricao" to "Dispositivo simulado; não é medição real.")
            finishConnect(candidate, "Simulador (sem hardware)", true, onDone)
        }.start()
    }

    fun connectUsb(device: UsbDevice, onDone: (DeviceInfo?, String?) -> Unit) {
        Thread {
            val description = UsbSerialTransport.describe(device)
            val chip = UsbSerialTransport.chipName(device)
            val usbManager = app.getSystemService(Context.USB_SERVICE) as? UsbManager
            val usbMap = UsbDiagnostics.describe(
                device = device,
                permissionGranted = UsbDiagnostics.permissionText(usbManager, device),
                chipName = chip,
            ) + mapOf("descricao" to description)
            app.diagnostics.simulated = false
            app.diagnostics.usbSnapshot = usbMap
            app.diagnostics.event(
                DiagnosticsCategory.USB_CONNECT,
                "transport.usb",
                "Tentando conectar dispositivo USB.",
                usbMap,
            )
            val transport = try {
                UsbSerialTransport(app.applicationContext, device, chip)
            } catch (exc: Exception) {
                app.diagnostics.report(
                    DiagnosticsCategory.USB_OPEN,
                    "transport.usb",
                    "Falha ao preparar o transporte USB: ${exc.message}",
                    exc,
                )
                main.post { onDone(null, "Falha ao preparar o transporte USB: ${exc.message}") }
                return@Thread
            }
            val logging = LoggingTransport(transport) { cmd, resp, ms ->
                app.diagnostics.protocol(cmd, resp, ms, "usb")
            }
            val extraInfo = DeviceInfo(
                model = "MINI60S/SARK100 (PC Link)",
                banner = "",
                usbVid = device.vendorId,
                usbPid = device.productId,
                usbChip = chip,
            )
            val candidate = Sark100Analyzer(
                transport = logging,
                identifyTimeoutMs = 1_500,
                commandTimeoutMs = 3_000,
                pointTimeoutMs = 4_000,
                simulated = false,
                extraDeviceInfo = extraInfo,
            )
            finishConnect(candidate, description, false, onDone)
        }.start()
    }

    /**
     * Conecta por Bluetooth SPP (perfil de porta serial) a um dispositivo já pareado no Android.
     * O Bluetooth do MINI60S é integrado ao aparelho e fala o mesmo protocolo PC Link do cabo USB.
     */
    fun connectBluetooth(device: BluetoothDevice, onDone: (DeviceInfo?, String?) -> Unit) {
        Thread {
            val name = try {
                AndroidBluetooth.displayName(device)
            } catch (_: Exception) {
                "dispositivo Bluetooth sem nome"
            }
            val description = "Bluetooth: $name"
            val snapshot = AndroidBluetooth.diagnosticsSnapshot()
            app.diagnostics.simulated = false
            app.diagnostics.usbSnapshot = snapshot
            app.diagnostics.event(
                DiagnosticsCategory.BLUETOOTH_CONNECT,
                "transport.bluetooth",
                "Tentando conectar dispositivo Bluetooth pareado.",
                snapshot,
            )
            val transport = AndroidBluetooth.transportFor(device)
            val logging = LoggingTransport(transport) { cmd, resp, ms ->
                app.diagnostics.protocol(cmd, resp, ms, "bluetooth")
            }
            val extraInfo = DeviceInfo(
                model = "MINI60S/SARK100 (PC Link)",
                banner = "",
                bluetoothName = name,
            )
            val candidate = Sark100Analyzer(
                transport = logging,
                identifyTimeoutMs = 1_500,
                commandTimeoutMs = 3_000,
                pointTimeoutMs = 4_000,
                simulated = false,
                extraDeviceInfo = extraInfo,
            )
            finishConnect(candidate, description, false, onDone, bluetooth = true)
        }.start()
    }

    private fun finishConnect(
        candidate: Analyzer,
        description: String,
        simulated: Boolean,
        onDone: (DeviceInfo?, String?) -> Unit,
        bluetooth: Boolean = false,
    ) {
        try {
            val deviceInfo = candidate.identify()
            val previous = analyzer
            analyzer = candidate
            info = deviceInfo
            connectionDescription = description
            isSimulated = simulated
            isBluetooth = bluetooth
            app.settings.preferredUsbKey = if (simulated) "simulador" else description
            app.diagnostics.event(
                if (bluetooth) DiagnosticsCategory.BLUETOOTH_CONNECT else DiagnosticsCategory.USB_CONNECT,
                "application.controller",
                "Conectado com sucesso: ${deviceInfo.model}",
                mapOf(
                    "simulado" to simulated.toString(),
                    "banner" to deviceInfo.banner,
                    "transporte" to if (bluetooth) "bluetooth" else "usb",
                ),
            )
            if (previous != null && previous !== candidate) {
                try {
                    previous.close()
                } catch (_: Exception) {
                }
            }
            main.post { onDone(deviceInfo, null) }
        } catch (exc: Exception) {
            try {
                candidate.close()
            } catch (_: Exception) {
            }
            val message = exc.message ?: exc.javaClass.simpleName
            val category = if (simulated) {
                DiagnosticsCategory.DEVICE_NOT_RECOGNIZED
            } else {
                DiagnosticsCategory.classifyConnectError(message)
            }
            app.diagnostics.report(
                category,
                "application.controller",
                "Falha na conexão: $message",
                exc,
            )
            main.post { onDone(null, message) }
        }
    }

    fun disconnect() {
        cancelFlag.set(true)
        val wasBluetooth = isBluetooth
        val current = analyzer
        analyzer = null
        info = null
        connectionDescription = ""
        isSimulated = false
        isBluetooth = false
        sweepRunning = false
        try {
            current?.close()
        } catch (_: Exception) {
        }
        app.diagnostics.event(
            if (wasBluetooth) DiagnosticsCategory.BLUETOOTH_CONNECT else DiagnosticsCategory.USB_CONNECT,
            "application.controller",
            "Desconectado pelo usuário.",
        )
    }

    fun cancelSweep() {
        if (sweepRunning) cancelFlag.set(true)
    }

    interface SweepCallback {
        fun onStarted(expectedPoints: Int)
        fun onProgress(point: SweepPoint, count: Int, expected: Int)
        fun onFinished(result: SweepResult?, measurementId: String?, error: String?)
    }

    fun startSweep(request: SweepRequest, callback: SweepCallback) {
        val current = analyzer
        if (current == null) {
            callback.onFinished(null, null, "Não há equipamento conectado. Conecte o MINI60S ou use o simulador.")
            return
        }
        if (sweepRunning) {
            callback.onFinished(null, null, "Já existe uma varredura em andamento.")
            return
        }
        try {
            request.validate(current.capabilities.minFrequencyHz, current.capabilities.maxFrequencyHz)
        } catch (exc: Exception) {
            callback.onFinished(null, null, exc.message ?: "Parâmetros inválidos.")
            return
        }
        sweepRunning = true
        cancelFlag.set(false)
        val expected = request.expectedPoints()
        callback.onStarted(expected)
        app.diagnostics.event(
            "sweep_start",
            "application.controller",
            "Varredura solicitada: ${request.startHz} a ${request.endHz} Hz, passo ${request.stepHz} Hz, $expected pontos.",
            mapOf("simulado" to isSimulated.toString()),
        )
        Thread {
            val deviceInfo = info ?: DeviceInfo(simulated = isSimulated)
            try {
                var lastAnnounced = 0
                val result = current.scan(
                    request = request,
                    onPoint = { point ->
                        val count = point.index + 1
                        if (count - lastAnnounced >= 5 || count == expected) {
                            lastAnnounced = count
                            main.post { callback.onProgress(point, count, expected) }
                        }
                    },
                    isCancelled = { cancelFlag.get() },
                )
                sweepRunning = false
                if (!result.completed) {
                    app.diagnostics.event(
                        DiagnosticsCategory.SCAN_ERROR,
                        "application.controller",
                        "Varredura interrompida: ${result.errorMessage}",
                    )
                    main.post { callback.onFinished(result, null, result.errorMessage ?: "Varredura interrompida.") }
                    return@Thread
                }
                val now = System.currentTimeMillis()
                val id = "m_$now"
                val measurement = Measurement(
                    id = id,
                    timestampEpochMs = now,
                    device = deviceInfo.copy(simulated = isSimulated),
                    request = request,
                    points = result.points,
                    markers = emptyList(),
                    notes = "",
                    simulated = isSimulated,
                    completed = true,
                )
                app.history.save(measurement)
                app.diagnostics.event(
                    "sweep_done",
                    "application.controller",
                    "Varredura concluída: ${measurement.points.size} pontos. Medição $id.",
                    mapOf("simulado" to isSimulated.toString()),
                )
                main.post { callback.onFinished(result, id, null) }
            } catch (exc: Exception) {
                sweepRunning = false
                val message = exc.message ?: exc.javaClass.simpleName
                app.diagnostics.report(
                    DiagnosticsCategory.classifyScanError(message),
                    "device.sark100",
                    "Falha na varredura: $message",
                    exc,
                )
                main.post { callback.onFinished(null, null, message) }
            }
        }.start()
    }

    fun measureAt(frequencyHz: Long, onDone: (SweepPoint?, String?) -> Unit) {
        val current = analyzer
        if (current == null) {
            onDone(null, "Não há equipamento conectado.")
            return
        }
        Thread {
            try {
                val point = current.measureAt(frequencyHz)
                main.post { onDone(point, null) }
            } catch (exc: Exception) {
                val message = exc.message ?: exc.javaClass.simpleName
                app.diagnostics.report(
                    DiagnosticsCategory.classifyScanError(message),
                    "device.sark100",
                    "Falha na medição pontual: $message",
                    exc,
                )
                main.post { onDone(null, message) }
            }
        }.start()
    }

    fun latestMeasurement(): Measurement? = app.history.latest()

    fun measurementToCsv(measurement: Measurement): String = MeasurementCodec.toCsv(measurement)
}
