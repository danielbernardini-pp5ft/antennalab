package br.org.antennalab.ui

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.transport.UsbDiagnostics
import br.org.antennalab.transport.UsbSerialTransport

class ConnectionActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var usbListContainer: LinearLayout
    private lateinit var infoView: TextView
    private lateinit var usbSupportView: TextView
    private var receiversRegistered = false
    private var pendingDevice: UsbDevice? = null
    private var busy = false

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
            "Se o seu MINI60S tem o módulo Bluetooth opcional, use o teste de conexão Bluetooth. " +
                "O pareamento é feito no Bluetooth do Android e o modo PC Link continua manual.",
        )
        usbSupportView = screen.addText("", focusable = true)
        screen.addButton("Abrir assistente de conexão (passo a passo)") {
            startActivity(Intent(this, ConnectionAssistantActivity::class.java))
        }
        screen.addButton("Conectar simulador (sem hardware)") { connectSimulator() }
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
        }
    }

    private fun disconnect() {
        antennaApp().controller.disconnect()
        screen.setStatus("Desconectado.")
        refreshUi()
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
        }
    }

    companion object {
        const val ACTION_USB_PERMISSION = "br.org.antennalab.USB_PERMISSION"
    }
}
