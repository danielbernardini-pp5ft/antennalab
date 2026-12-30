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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import br.org.antennalab.assistant.ConnectionAssistant
import br.org.antennalab.assistant.ConnectionStep
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.transport.UsbDiagnostics
import br.org.antennalab.transport.UsbSerialTransport

/**
 * Assistente de conexão com o equipamento: guia o usuário passo a passo
 * (modo PC Link, cabo OTG, escolha do USB, permissão e confirmação) e
 * oferece orientação prática em caso de falha.
 */
class ConnectionAssistantActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private var step = ConnectionStep.PREPARAR_APARELHO
    private var showPcLinkHelp = false
    private var busy = false
    private var busyMessage = "Conectando… aguarde."
    private var pendingDevice: UsbDevice? = null
    private var lastError: String? = null
    private var lastCategory: String = ""
    private var receiversRegistered = false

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
                        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
                        pendingDevice?.let { dev ->
                            antennaApp().diagnostics.usbSnapshot = UsbDiagnostics.describe(
                                dev,
                                UsbDiagnostics.permissionText(manager, dev),
                            )
                        }
                        lastCategory = DiagnosticsCategory.USB_PERMISSION
                        lastError = "Permissão de acesso ao USB negada."
                        antennaApp().diagnostics.report(
                            DiagnosticsCategory.USB_PERMISSION,
                            "ui.connection_assistant",
                            "Permissão de acesso ao USB negada no assistente de conexão.",
                        )
                        render()
                    }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = @Suppress("DEPRECATION")
                    intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                    if (device != null) {
                        val app = antennaApp()
                        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
                        app.diagnostics.usbSnapshot = UsbDiagnostics.describe(
                            device,
                            UsbDiagnostics.permissionText(manager, device),
                        )
                        app.diagnostics.event(
                            DiagnosticsCategory.USB_CONNECT,
                            "ui.connection_assistant",
                            "Dispositivo USB conectado durante o assistente.",
                            mapOf("descricao" to UsbSerialTransport.describe(device)),
                        )
                    }
                    if (step == ConnectionStep.SELECIONAR_DISPOSITIVO) render()
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    @Suppress("DEPRECATION")
                    val device = intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
                    val app = antennaApp()
                    if (app.controller.isConnected && !app.controller.isSimulated) {
                        app.controller.disconnect()
                        app.diagnostics.event(
                            DiagnosticsCategory.USB_CONNECT,
                            "ui.connection_assistant",
                            "Equipamento USB desconectado durante o assistente.",
                            mapOf("descricao" to (device?.let { UsbSerialTransport.describe(it) } ?: "desconhecido")),
                        )
                        lastCategory = DiagnosticsCategory.SERIAL_ERROR
                        lastError = "O cabo USB foi desconectado."
                        busy = false
                        step = ConnectionStep.SELECIONAR_DISPOSITIVO
                        render()
                    } else if (step == ConnectionStep.SELECIONAR_DISPOSITIVO) {
                        render()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (antennaApp().controller.isConnected) {
            step = ConnectionStep.CONFERIR_CONEXAO
        }
        if (!receiversRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_USB_PERMISSION)
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
            ContextCompat.registerReceiver(this, usbReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiversRegistered = true
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroy() {
        if (receiversRegistered) {
            try {
                unregisterReceiver(usbReceiver)
            } catch (_: Exception) {
            }
            receiversRegistered = false
        }
        super.onDestroy()
    }

    private fun render() {
        screen = ScreenBuilder(this, "Assistente de conexão")
        screen.addText("Passo ${step.number} de ${ConnectionStep.TOTAL}.")
        when (step) {
            ConnectionStep.PREPARAR_APARELHO -> renderPrepare()
            ConnectionStep.CONECTAR_CABO -> renderCable()
            ConnectionStep.SELECIONAR_DISPOSITIVO -> renderSelect()
            ConnectionStep.CONFERIR_CONEXAO -> renderConfirm()
            ConnectionStep.CONCLUIDO -> renderFinished()
        }
        screen.attach()
    }

    private fun renderPrepare() {
        screen.addHeading(ConnectionAssistant.title(step))
        screen.addText(
            "1. Ligue o MINI60S.\n" +
                "2. Pressione o botão SET até o LCD mostrar PC Link.\n" +
                "3. Pressione DOWN. O LCD deve mostrar Waiting Link.\n\n" +
                "O aplicativo não consegue entrar no modo PC Link sozinho. Esse passo é sempre manual.",
            focusable = true,
            liveRegion = true,
        )
        if (showPcLinkHelp) {
            screen.addText(
                "Se não aparecer PC Link: pressione SET devagar, um toque por vez, até aparecer a opção. " +
                    "Se o LCD mostrar outra função, continue pressionando SET. Se demorar muito, o modo PC Link " +
                    "pode expirar: coloque de novo em PC Link antes de conectar.",
                focusable = true,
                liveRegion = true,
            )
        }
        screen.addButton("O LCD mostra Waiting Link — continuar") {
            showPcLinkHelp = false
            step = ConnectionStep.CONECTAR_CABO
            render()
        }
        screen.addButton(
            if (showPcLinkHelp) "Ocultar ajuda do PC Link" else "Não encontro PC Link no LCD — ver ajuda",
        ) {
            showPcLinkHelp = !showPcLinkHelp
            render()
        }
        screen.addButton("Teste de conexão Bluetooth com o analizador") {
            startActivity(Intent(this, BluetoothTestActivity::class.java))
        }
        screen.addButton("Usar o simulador (sem hardware)") { connectSimulator() }
    }

    private fun renderCable() {
        screen.addHeading(ConnectionAssistant.title(step))
        screen.addText(
            "1. Conecte um adaptador OTG (adaptador que liga cabos USB no celular ou tablet) na entrada de carga.\n" +
                "2. Conecte o cabo USB do MINI60S no adaptador.\n" +
                "3. Mantenha o MINI60S ligado e no modo PC Link, com o LCD mostrando Waiting Link.",
            focusable = true,
            liveRegion = true,
        )
        screen.addText(usbHostSummary(), focusable = true)
        screen.addText(
            "São aceitos conversores seriais FTDI, CH340, CP210x, PL2303 e CDC-ACM. " +
                "O chip do seu conversor é mostrado e guardado no diagnóstico.",
            focusable = true,
        )
        screen.addButton("Já conectei o cabo — verificar dispositivos USB") {
            lastError = null
            lastCategory = ""
            step = ConnectionStep.SELECIONAR_DISPOSITIVO
            render()
        }
        screen.addButton("Teste de conexão Bluetooth com o analizador") {
            startActivity(Intent(this, BluetoothTestActivity::class.java))
        }
        screen.addButton("Voltar ao passo anterior") {
            step = ConnectionStep.PREPARAR_APARELHO
            render()
        }
        screen.addButton("Usar o simulador (sem hardware)") { connectSimulator() }
    }

    private fun renderSelect() {
        screen.addHeading(ConnectionAssistant.title(step))
        if (busy) {
            screen.addText(busyMessage, focusable = true, liveRegion = true)
            return
        }
        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        val devices = manager.deviceList.values.toList()
        val hostSupported = packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)

        lastError?.let { error ->
            screen.addHeading("Não foi possível conectar")
            screen.addText(
                "$error\n\n${ConnectionAssistant.tipFor(lastCategory, error)}",
                focusable = true,
                liveRegion = true,
            )
            screen.addButton("Tentar novamente") {
                lastError = null
                lastCategory = ""
                render()
            }
            screen.addButton("Registrar este problema no diagnóstico") { saveProblemReport() }
            screen.addButton("Abrir Diagnóstico") {
                startActivity(Intent(this, DiagnosticsActivity::class.java))
            }
        }

        if (devices.isEmpty()) {
            screen.addText(
                "Nenhum dispositivo USB encontrado.\n\n" +
                    "Verifique:\n" +
                    "• o adaptador OTG está bem encaixado no celular ou tablet?\n" +
                    "• o cabo USB está bom e conectado no MINI60S?\n" +
                    "• o MINI60S está ligado e o LCD mostra Waiting Link?\n" +
                    "• se possível, tente outro cabo ou outro aparelho com OTG.",
                focusable = true,
                liveRegion = true,
            )
            if (!hostSupported) {
                screen.addText(
                    "Este aparelho não informa suporte a USB Host (OTG). Use um celular ou tablet com OTG " +
                        "ou um adaptador OTG alimentado.",
                    focusable = true,
                )
            }
            screen.addButton("Atualizar lista de dispositivos USB") { render() }
            screen.addButton("Voltar ao passo anterior") {
                step = ConnectionStep.CONECTAR_CABO
                render()
            }
        } else {
            screen.addText(
                "${devices.size} dispositivo(s) USB encontrado(s). Toque em Conectar no dispositivo do MINI60S " +
                    "e confirme a permissão na janela do Android.",
                focusable = true,
                liveRegion = true,
            )
            for (device in devices) {
                val description = UsbSerialTransport.describe(device)
                val button = screen.addButton("Conectar: $description") { requestPermissionAndConnect(device) }
                button.contentDescription = "Conectar dispositivo USB. $description"
                screen.addText(description, focusable = true)
            }
            screen.addButton("Atualizar lista de dispositivos USB") { render() }
            screen.addButton("Voltar ao passo anterior") {
                step = ConnectionStep.CONECTAR_CABO
                render()
            }
        }
        screen.addButton("Usar o simulador (sem hardware)") { connectSimulator() }
    }

    private fun renderConfirm() {
        screen.addHeading(ConnectionAssistant.title(step))
        val controller = antennaApp().controller
        val info = controller.info
        if (!controller.isConnected || info == null) {
            screen.addText(
                "Nenhum equipamento conectado no momento. Se você desligou o MINI60S ou tirou o cabo, " +
                    "conecte de novo e tente outra vez.",
                focusable = true,
                liveRegion = true,
            )
            screen.addButton("Voltar ao passo 3 (escolher dispositivo)") {
                step = ConnectionStep.SELECIONAR_DISPOSITIVO
                render()
            }
            screen.addButton("Recomeçar do passo 1") {
                step = ConnectionStep.PREPARAR_APARELHO
                render()
            }
            return
        }
        val text = buildString {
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
            append(
                when {
                    controller.isSimulated ->
                        "Modo: SIMULAÇÃO — os dados NÃO vêm do equipamento físico."
                    controller.isBluetooth -> "Modo: equipamento físico (Bluetooth)."
                    else -> "Modo: equipamento físico (USB)."
                },
            )
        }
        screen.addText(text, focusable = true, liveRegion = true)
        screen.addButton("Continuar") {
            step = ConnectionStep.CONCLUIDO
            render()
        }
        screen.addButton("Desconectar e escolher outro dispositivo") {
            controller.disconnect()
            step = ConnectionStep.SELECIONAR_DISPOSITIVO
            render()
        }
        screen.addButton("Voltar ao início") { finish() }
    }

    private fun renderFinished() {
        screen.addHeading(ConnectionAssistant.title(step))
        val controller = antennaApp().controller
        val simulated = controller.isConnected && controller.isSimulated
        val text = when {
            !controller.isConnected ->
                "A conexão foi encerrada. Se precisar, use o assistente de novo para conectar o MINI60S."
            simulated ->
                "MODO SIMULAÇÃO: os dados da varredura serão simulados e não vêm do equipamento físico. " +
                    "Na tela Varredura você escolhe a faixa, o passo e inicia a varredura."
            else ->
                "O MINI60S está conectado e pronto para medir. Na tela Varredura você escolhe a faixa e o passo. " +
                    "Na tela Resultados você vê a análise e exporta os dados."
        }
        screen.addText(text, focusable = true, liveRegion = true)
        screen.addButton("Abrir Varredura") { startActivity(Intent(this, SweepActivity::class.java)) }
        screen.addButton("Abrir assistente de calibração") {
            startActivity(Intent(this, CalibrationAssistantActivity::class.java))
        }
        screen.addButton("Abrir Diagnóstico") { startActivity(Intent(this, DiagnosticsActivity::class.java)) }
        screen.addButton("Voltar ao início") { finish() }
    }

    private fun usbHostSummary(): String =
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) {
            "USB Host (OTG) neste aparelho: suportado."
        } else {
            "USB Host (OTG) neste aparelho: não informado. Se o MINI60S não aparecer na lista, " +
                "use um celular ou tablet com OTG ou um adaptador OTG alimentado."
        }

    private fun connectSimulator() {
        if (busy) return
        busy = true
        busyMessage = "Conectando ao simulador…"
        render()
        antennaApp().controller.connectSimulator { _, error ->
            busy = false
            if (error != null) {
                lastError = "Falha ao conectar o simulador: $error"
                lastCategory = DiagnosticsCategory.DEVICE_NOT_RECOGNIZED
            } else {
                lastError = null
                lastCategory = ""
                step = ConnectionStep.CONFERIR_CONEXAO
            }
            render()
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
        busyMessage = "Aguardando a janela de permissão do Android. Toque em Permitir ou OK."
        pendingDevice = device
        antennaApp().diagnostics.usbSnapshot = UsbDiagnostics.describe(device, false)
        antennaApp().diagnostics.event(
            DiagnosticsCategory.USB_PERMISSION,
            "ui.connection_assistant",
            "Solicitando permissão de acesso ao USB no assistente.",
            mapOf("descricao" to UsbSerialTransport.describe(device)),
        )
        render()
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        val pendingIntent = PendingIntent.getBroadcast(this, 0, intent, flags)
        try {
            manager.requestPermission(device, pendingIntent)
        } catch (exc: Exception) {
            busy = false
            lastCategory = DiagnosticsCategory.USB_PERMISSION
            lastError = "Não foi possível solicitar permissão USB: ${exc.message}"
            antennaApp().diagnostics.report(
                DiagnosticsCategory.USB_PERMISSION,
                "ui.connection_assistant",
                "Falha ao solicitar permissão USB no assistente: ${exc.message}",
                exc,
            )
            render()
        }
    }

    private fun connectUsbDevice(device: UsbDevice) {
        busy = true
        busyMessage = "Conectando por USB…"
        render()
        antennaApp().controller.connectUsb(device) { _, error ->
            busy = false
            if (error != null) {
                lastCategory = DiagnosticsCategory.classifyConnectError(error)
                lastError = error
                step = ConnectionStep.SELECIONAR_DISPOSITIVO
            } else {
                lastError = null
                lastCategory = ""
                step = ConnectionStep.CONFERIR_CONEXAO
            }
            render()
        }
    }

    private fun saveProblemReport() {
        val app = antennaApp()
        val manager = getSystemService(Context.USB_SERVICE) as UsbManager
        val devices = manager.deviceList.values.map { UsbSerialTransport.describe(it) }
        val message = lastError ?: "dispositivo não encontrado"
        val description = buildString {
            append("Assistente de conexão, passo ${step.number} de ${ConnectionStep.TOTAL} ")
            append("(${ConnectionAssistant.title(step)}). ")
            append("Problema: $message. ")
            append("Categoria: ${lastCategory.ifBlank { "desconhecida" }}. ")
            append("Dispositivos USB no momento: ${devices.joinToString("; ").ifBlank { "nenhum" }}. ")
            append("Orientação mostrada: ${ConnectionAssistant.tipFor(lastCategory, message)}")
        }
        val report = app.diagnostics.createReport(
            category = "manual_report",
            module = "ui.connection_assistant",
            description = description,
            simulatedFlag = app.controller.isSimulated,
        )
        screen.setStatus(
            "Relatório ${report.id.take(8)} guardado no diagnóstico. Abra Diagnóstico para ver e enviar.",
        )
    }

    companion object {
        const val ACTION_USB_PERMISSION = "br.org.antennalab.USB_PERMISSION"
    }
}
