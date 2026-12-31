package br.org.antennalab.ui

import android.Manifest
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import br.org.antennalab.assistant.ConnectionAssistant
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.transport.AndroidBluetooth
import br.org.antennalab.transport.UsbDiagnostics
import br.org.antennalab.transport.UsbSerialTransport

class ConnectionActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var usbListContainer: LinearLayout
    private lateinit var infoView: TextView
    private lateinit var usbSupportView: TextView
    private lateinit var bluetoothSupportView: TextView
    private lateinit var bluetoothListContainer: LinearLayout
    private var bluetoothDevices: List<BluetoothDevice> = emptyList()
    private var pendingConnectBluetooth: BluetoothDevice? = null
    private var bluetoothPermissionPending = false
    private var receiversRegistered = false
    private var pendingDevice: UsbDevice? = null
    private var busy = false

    private val bluetoothPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            onBluetoothPermissionResult(granted)
        }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_USB_PERMISSION -> {
                    val device = @Suppress("DEPRECATION")
                    intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val target = device ?: pendingDevice
                    if (granted && target != null) {
                        connectUsbDevice(target)
                    } else {
                        busy = false
                        val app = antennaApp()
                        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
                        pendingDevice?.let { dev ->
                            app.diagnostics.usbSnapshot = UsbDiagnostics.describe(
                                dev,
                                UsbDiagnostics.permissionText(manager, dev),
                            )
                        }
                        app.diagnostics.report(
                            DiagnosticsCategory.USB_PERMISSION,
                            "transport.usb",
                            "Permissão de acesso ao USB negada para o dispositivo ${pendingDevice?.deviceName ?: "desconhecido"}.",
                        )
                        screen.setStatus("Permissão de acesso ao USB negada. Sem ela não é possível abrir a porta serial.")
                        refreshUi()
                        listUsbDevices()
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = @Suppress("DEPRECATION")
                    intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                    handleDeviceAttached(device)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = @Suppress("DEPRECATION")
                    intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                    val app = antennaApp()
                    if (app.controller.isConnected && !app.controller.isSimulated) {
                        app.controller.disconnect()
                        app.diagnostics.event(
                            DiagnosticsCategory.USB_CONNECT,
                            "transport.usb",
                            "Equipamento USB desconectado inesperadamente.",
                            mapOf("descricao" to (device?.let { UsbSerialTransport.describe(it) } ?: "desconhecido")),
                        )
                        screen.setStatus("Equipamento USB desconectado. Reconecte o cabo e toque em Conectar novamente.")
                        refreshUi()
                    } else {
                        screen.setStatus("Dispositivo USB removido.")
                    }
                    listUsbDevices()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Conexão")
        screen.addText(
            "O MINI60S precisa estar no modo PC Link. No aparelho, pressione SET até aparecer PC Link " +
                "e depois DOWN. O LCD deve mostrar Waiting Link. Depois use um adaptador OTG e conecte o " +
                "cabo USB do MINI60S ao celular. O aplicativo não consegue entrar no PC Link sozinho.",
        )
        screen.addText(
            "O MINI60S tem Bluetooth integrado ao aparelho. Para conectar sem cabo, use a seção Conexão " +
                "Bluetooth com o analizador abaixo. O pareamento é feito no Bluetooth do Android e o modo PC " +
                "Link continua manual.",
        )
        usbSupportView = screen.addText("", focusable = true)
        screen.addButton("Abrir assistente de conexão (passo a passo)") {
            startActivity(Intent(this, ConnectionAssistantActivity::class.java))
        }
        screen.addButton("Conectar simulador (sem hardware)") { connectSimulator() }
        screen.addHeading("Conexão Bluetooth com o analizador")
        screen.addText(
            "Ligue o Bluetooth do Android e pareie o MINI60S no Bluetooth do Android (se pedir PIN, consulte " +
                "o manual do aparelho). Depois escolha o dispositivo pareado abaixo. O MINI60S precisa estar em " +
                "PC Link (LCD mostrando Waiting Link).",
        )
        bluetoothSupportView = screen.addText("", focusable = true, liveRegion = true)
        bluetoothListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        screen.addView(bluetoothListContainer)
        screen.addButton("Atualizar dispositivos Bluetooth pareados") { listBluetoothWithPermission() }
        screen.addButton("Abrir Bluetooth do Android para parear") { openBluetoothSettings() }
        screen.addButton("Teste de conexão Bluetooth com o analizador") {
            startActivity(Intent(this, BluetoothTestActivity::class.java))
        }
        screen.addButton("Desconectar") { disconnect() }
        screen.addButton("Atualizar lista de dispositivos USB") { listUsbDevices() }
        screen.addHeading("Dispositivos USB conectados")
        screen.addText(
            "São aceitos conversores seriais FTDI, CH340, CP210x, PL2303 e CDC-ACM. " +
                "O chip da sua unidade será mostrado abaixo e guardado no diagnóstico.",
        )
        usbListContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        screen.addView(usbListContainer)
        screen.addHeading("Estado da conexão")
        infoView = screen.addText("", focusable = true)
        screen.attach()
        refreshBluetooth()
    }

    override fun onResume() {
        super.onResume()
        if (!receiversRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_USB_PERMISSION)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            }
            ContextCompat.registerReceiver(this, usbReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiversRegistered = true
        }
        updateUsbSupport()
        refreshUi()
        listUsbDevices()
        refreshBluetooth()
    }

    private fun updateUsbSupport() {
        val supported = packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        usbSupportView.text = if (supported) {
            "USB Host (OTG): suportado pelo aparelho."
        } else {
            "USB Host (OTG): não informado por este aparelho. Se o MINI60S não aparecer na lista, " +
                "use um celular ou tablet com OTG ou um adaptador compatível."
        }
    }

    private fun handleDeviceAttached(device: UsbDevice?) {
        val app = antennaApp()
        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        if (device != null) {
            val description = UsbSerialTransport.describe(device)
            app.diagnostics.usbSnapshot = UsbDiagnostics.describe(
                device,
                UsbDiagnostics.permissionText(manager, device),
            )
            app.diagnostics.event(
                DiagnosticsCategory.USB_CONNECT,
                "transport.usb",
                "Dispositivo USB conectado.",
                mapOf("descricao" to description),
            )
            val canReconnectAutomatically = !app.controller.isConnected &&
                app.settings.preferredUsbKey == description && manager.hasPermission(device)
            if (canReconnectAutomatically && !busy) {
                screen.setStatus("Dispositivo USB reconhecido novamente. Reconectando…")
                connectUsbDevice(device)
                return
            }
            screen.setStatus("Dispositivo USB conectado. Toque em Conectar no dispositivo desejado.")
        } else {
            screen.setStatus("Dispositivo USB conectado.")
        }
        refreshUi()
        listUsbDevices()
    }

    override fun onPause() {
        super.onPause()
        if (receiversRegistered) {
            try {
                unregisterReceiver(usbReceiver)
            } catch (_: Exception) {
            }
            receiversRegistered = false
        }
    }

    private fun refreshUi() {
        val app = antennaApp()
        val controller = app.controller
        val info = controller.info
        val text = if (!controller.isConnected || info == null) {
            "Desconectado."
        } else {
            buildString {
                append("Conectado: ${info.model}.\n")
                append("Banner do aparelho: ${info.banner.ifBlank { "não recebido (pode ter sido enviado antes de abrir a porta)" }}.\n")
                append("Firmware: ${info.firmware}.\n")
                val vid = info.usbVid
                val pid = info.usbPid
                if (vid != null && pid != null) {
                    append("USB: VID ${UsbSerialTransport.hex(vid)}, PID ${UsbSerialTransport.hex(pid)}.\n")
                    append("Chip serial: ${info.usbChip ?: "desconhecido"}.\n")
                }
                if (!info.bluetoothName.isNullOrBlank()) {
                    append("Bluetooth: ${info.bluetoothName} (perfil SPP).\n")
                }
                val mode = when {
                    controller.isSimulated -> "SIMULAÇÃO — os dados NÃO vêm do equipamento físico"
                    controller.isBluetooth -> "equipamento físico (Bluetooth)"
                    else -> "equipamento físico (USB)"
                }
                append("Modo: $mode.")
            }
        }
        infoView.text = text
    }

    private fun connectSimulator() {
        if (busy) return
        busy = true
        screen.setStatus("Conectando ao simulador…")
        antennaApp().controller.connectSimulator { info, error ->
            busy = false
            if (error != null) {
                screen.setStatus("Falha ao conectar o simulador: $error")
            } else {
                screen.setStatus(
                    "Conectado ao SIMULADOR (${info?.model ?: "MINI60S"}). Atenção: os dados são simulados, não vêm do equipamento físico.",
                )
            }
            refreshUi()
            renderBluetoothList()
        }
    }

    private fun disconnect() {
        antennaApp().controller.disconnect()
        screen.setStatus("Desconectado.")
        refreshUi()
    }

    private fun refreshBluetooth() {
        val adapter = AndroidBluetooth.adapter(this)
        bluetoothDevices = emptyList()
        if (adapter == null) {
            bluetoothSupportView.text =
                "Bluetooth não disponível neste aparelho. Use o cabo USB com OTG ou o simulador interno."
            renderBluetoothList()
            return
        }
        if (!AndroidBluetooth.hasConnectPermission(this)) {
            bluetoothSupportView.text =
                "Permissão de Bluetooth necessária para listar e conectar os dispositivos pareados. " +
                    "Toque em Atualizar dispositivos Bluetooth pareados e permita o acesso a dispositivos próximos."
            renderBluetoothList()
            return
        }
        if (!AndroidBluetooth.isEnabled(this)) {
            bluetoothSupportView.text =
                "Bluetooth desligado. Ligue o Bluetooth no Android e toque em Atualizar dispositivos Bluetooth pareados."
            renderBluetoothList()
            return
        }
        bluetoothDevices = try {
            AndroidBluetooth.bondedDevices(this)
        } catch (_: Exception) {
            emptyList()
        }
        bluetoothSupportView.text = if (bluetoothDevices.isEmpty()) {
            "Bluetooth ligado. Nenhum dispositivo Bluetooth pareado. Pareie o MINI60S no Bluetooth do Android " +
                "(se pedir PIN, consulte o manual do aparelho) e toque em Atualizar dispositivos Bluetooth pareados."
        } else {
            "Bluetooth ligado. ${bluetoothDevices.size} dispositivo(s) pareado(s). Escolha o dispositivo do " +
                "analisador abaixo ou toque em Teste de conexão Bluetooth com o analizador."
        }
        renderBluetoothList()
    }

    private fun renderBluetoothList() {
        bluetoothListContainer.removeAllViews()
        for (device in bluetoothDevices) {
            val name = AndroidBluetooth.displayName(device)
            val label = TextView(this).apply {
                text = "Pareado: $name"
                isFocusable = true
                setPadding(0, dp(this@ConnectionActivity, 4), 0, 0)
            }
            bluetoothListContainer.addView(label)
            val button = Button(this).apply {
                text = "Conectar por Bluetooth: $name"
                isAllCaps = false
                contentDescription = "Conectar ao analisador por Bluetooth com $name"
                minHeight = dp(this@ConnectionActivity, 48)
                isEnabled = !busy
                setOnClickListener { connectBluetoothWithPermission(device) }
            }
            bluetoothListContainer.addView(button)
        }
    }

    private fun listBluetoothWithPermission() {
        if (AndroidBluetooth.adapter(this) == null) {
            refreshBluetooth()
            screen.setStatus("Bluetooth não disponível neste aparelho. Use o cabo USB com OTG ou o simulador interno.")
            return
        }
        if (!AndroidBluetooth.hasConnectPermission(this)) {
            pendingConnectBluetooth = null
            bluetoothPermissionPending = true
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        refreshBluetooth()
        screen.setStatus(
            when {
                !AndroidBluetooth.isEnabled(this) ->
                    "Bluetooth desligado. Ligue o Bluetooth no Android e tente de novo."
                bluetoothDevices.isEmpty() ->
                    "Nenhum dispositivo Bluetooth pareado. Pareie o MINI60S no Bluetooth do Android."
                else ->
                    "${bluetoothDevices.size} dispositivo(s) Bluetooth pareado(s). Toque em Conectar por Bluetooth para conectar o analisador."
            },
        )
    }

    private fun connectBluetoothWithPermission(device: BluetoothDevice) {
        if (busy) return
        if (!AndroidBluetooth.hasConnectPermission(this)) {
            pendingConnectBluetooth = device
            bluetoothPermissionPending = true
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        connectBluetoothDevice(device)
    }

    private fun connectBluetoothDevice(device: BluetoothDevice) {
        if (busy) return
        val name = AndroidBluetooth.displayName(device)
        busy = true
        renderBluetoothList()
        screen.setStatus("Conectando por Bluetooth com $name… aguarde.")
        antennaApp().diagnostics.event(
            DiagnosticsCategory.BLUETOOTH_CONNECT,
            "ui.connection",
            "Conexão Bluetooth iniciada para dispositivo pareado.",
        )
        antennaApp().controller.connectBluetooth(device) { info, error ->
            busy = false
            if (error != null) {
                val category = DiagnosticsCategory.classifyConnectError(error)
                screen.setStatus(
                    "Falha na conexão Bluetooth com $name: $error\n\n" +
                        ConnectionAssistant.tipFor(category, error),
                )
            } else {
                screen.setStatus(
                    "Conectado por Bluetooth com $name: ${info?.model ?: "MINI60S/SARK100"}. " +
                        "Use Varredura ou o assistente de calibração.",
                )
            }
            refreshUi()
            refreshBluetooth()
        }
    }

    private fun onBluetoothPermissionResult(granted: Boolean) {
        bluetoothPermissionPending = false
        val device = pendingConnectBluetooth
        pendingConnectBluetooth = null
        if (granted) {
            if (device != null) {
                connectBluetoothDevice(device)
            } else {
                listBluetoothWithPermission()
            }
            return
        }
        busy = false
        antennaApp().diagnostics.report(
            DiagnosticsCategory.BLUETOOTH_PERMISSION,
            "ui.connection",
            "Permissão Bluetooth negada na tela de conexão.",
        )
        screen.setStatus(
            "Permissão de Bluetooth negada. Sem ela o Android não deixa listar nem conectar os dispositivos " +
                "Bluetooth. Toque em Atualizar dispositivos Bluetooth pareados e permita o acesso a dispositivos próximos.",
        )
        refreshBluetooth()
    }

    private fun openBluetoothSettings() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (exc: Exception) {
            screen.setStatus("Não foi possível abrir as configurações de Bluetooth: ${exc.message}")
        }
    }

    private fun listUsbDevices() {
        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        val container = usbListContainer
        container.removeAllViews()
        val devices = manager.deviceList.values.toList()
        if (devices.isEmpty()) {
            screen.setStatus(
                if (!packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) {
                    "Este aparelho não informa suporte a USB Host (OTG) e nenhum dispositivo USB foi encontrado."
                } else {
                    "Nenhum dispositivo USB conectado neste momento."
                },
            )
            return
        }
        screen.setStatus("${devices.size} dispositivo(s) USB encontrado(s).")
        for (device in devices) {
            val description = UsbSerialTransport.describe(device)
            val button = android.widget.Button(this).apply {
                text = "Conectar: $description"
                isAllCaps = false
                contentDescription = "Conectar dispositivo USB. $description"
                minHeight = dp(this@ConnectionActivity, 48)
                setOnClickListener { requestPermissionAndConnect(device) }
            }
            container.addView(button)
            val info = TextView(this).apply {
                text = description
                isFocusable = true
                setPadding(0, dp(this@ConnectionActivity, 2), 0, dp(this@ConnectionActivity, 8))
            }
            container.addView(info)
        }
    }

    private fun requestPermissionAndConnect(device: UsbDevice) {
        if (busy) return
        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        if (manager.hasPermission(device)) {
            connectUsbDevice(device)
            return
        }
        busy = true
        pendingDevice = device
        antennaApp().diagnostics.usbSnapshot = UsbDiagnostics.describe(device, false)
        antennaApp().diagnostics.event(
            DiagnosticsCategory.USB_PERMISSION,
            "transport.usb",
            "Solicitando permissão de acesso ao USB.",
            mapOf("descricao" to UsbSerialTransport.describe(device)),
        )
        screen.setStatus("Solicitando permissão de acesso ao USB. Confirme na janela do Android.")
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val pendingIntent = PendingIntent.getBroadcast(this, 0, intent, flags)
        try {
            manager.requestPermission(device, pendingIntent)
        } catch (exc: Exception) {
            busy = false
            screen.setStatus("Não foi possível solicitar permissão USB: ${exc.message}")
            antennaApp().diagnostics.report(
                DiagnosticsCategory.USB_PERMISSION,
                "transport.usb",
                "Falha ao solicitar permissão USB: ${exc.message}",
                exc,
            )
        }
    }

    private fun connectUsbDevice(device: UsbDevice) {
        busy = true
        screen.setStatus("Conectando por USB…")
        antennaApp().controller.connectUsb(device) { info, error ->
            busy = false
            if (error != null) {
                screen.setStatus(
                    "Falha na conexão. $error\n\nVerifique se o MINI60S está ligado e no modo PC Link " +
                        "(SET até PC Link, depois DOWN). O relatório de diagnóstico foi guardado.",
                )
            } else {
                screen.setStatus("Conectado com sucesso: ${info?.model ?: "MINI60S/SARK100"}.")
            }
            refreshUi()
            listUsbDevices()
            renderBluetoothList()
        }
    }

    companion object {
        const val ACTION_USB_PERMISSION = "br.org.antennalab.USB_PERMISSION"
    }
}
