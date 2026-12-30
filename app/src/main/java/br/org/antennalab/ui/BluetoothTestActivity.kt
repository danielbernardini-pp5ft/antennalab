package br.org.antennalab.ui

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.assistant.ConnectionAssistant
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.domain.DeviceInfo
import br.org.antennalab.transport.AndroidBluetooth

/**
 * Teste de conexão Bluetooth (perfil SPP) com o MINI60S/SARK100 com módulo Bluetooth opcional.
 *
 * O pareamento é feito pelo usuário no Bluetooth do Android e o modo PC Link é sempre manual.
 * O teste lista os dispositivos já pareados e envia o mesmo comando somente leitura `imp`
 * do protocolo PC Link para identificar o analisador. Se um responder, a conexão fica ativa
 * e o app pode medir e varrer pelo Bluetooth como faz pelo cabo USB.
 */
class BluetoothTestActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var supportView: TextView
    private lateinit var listContainer: LinearLayout

    private var busy = false
    private var devices: List<BluetoothDevice> = emptyList()
    private var pendingAction = Action.NONE
    private var pendingDevice: BluetoothDevice? = null
    private var results: List<String> = emptyList()
    private var nextIndex = 0

    private enum class Action { NONE, LIST, TEST_ALL, TEST_ONE }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            onPermissionResult(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Conexão Bluetooth com o analizador")
        screen.addText(
            "O MINI60S pode ter um módulo Bluetooth opcional (por exemplo HC-06/BC04). O aplicativo usa o " +
                "perfil SPP (porta serial) para falar o mesmo protocolo PC Link do cabo USB. O pareamento é " +
                "feito no Bluetooth do Android e o modo PC Link continua manual no aparelho.",
            focusable = true,
        )
        screen.addText(
            "Antes de testar: 1) ligue o analisador e ponha em PC Link (SET até PC Link, depois DOWN; o LCD " +
                "deve mostrar Waiting Link). 2) No Bluetooth do Android, pareie o módulo do analisador (o PIN " +
                "habitual é 1234; consulte o manual do módulo). 3) Volte e toque em Testar conexão Bluetooth " +
                "com o analizador ou escolha um dispositivo na lista.",
            focusable = true,
        )
        screen.addButton("Testar conexão Bluetooth com o analizador") { testAll() }
        screen.addButton("Verificar dispositivos Bluetooth pareados") { listWithPermission() }
        screen.addButton("Abrir Bluetooth do Android para parear") { openBluetoothSettings() }
        supportView = screen.addText("", focusable = true, liveRegion = true)
        screen.addHeading("Dispositivos Bluetooth pareados")
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        screen.addView(listContainer)
        screen.attach()
        refreshSupport()
    }

    override fun onResume() {
        super.onResume()
        refreshSupport()
        refreshListIfAllowed()
    }

    private fun refreshSupport() {
        val adapter = AndroidBluetooth.adapter(this)
        supportView.text = when {
            adapter == null ->
                "Bluetooth não disponível neste aparelho. Use o cabo USB com OTG ou o simulador interno."
            !AndroidBluetooth.hasConnectPermission(this) ->
                "O Android vai pedir permissão para acessar dispositivos próximos (Bluetooth) ao tocar em " +
                    "Testar ou Verificar."
            !AndroidBluetooth.isEnabled(this) ->
                "Bluetooth desligado. Ligue o Bluetooth nas configurações do Android e toque em Verificar " +
                    "dispositivos Bluetooth pareados."
            else -> "Bluetooth ligado."
        }
    }

    private fun refreshListIfAllowed() {
        if (busy) return
        if (AndroidBluetooth.adapter(this) == null) return
        if (!AndroidBluetooth.hasConnectPermission(this)) return
        if (!AndroidBluetooth.isEnabled(this)) {
            devices = emptyList()
            renderList()
            return
        }
        devices = try {
            AndroidBluetooth.bondedDevices(this)
        } catch (_: Exception) {
            emptyList()
        }
        renderList()
    }

    private fun listWithPermission() {
        if (busy) return
        if (AndroidBluetooth.adapter(this) == null) {
            refreshSupport()
            screen.setStatus("Bluetooth não disponível neste aparelho. Use o cabo USB com OTG ou o simulador interno.")
            return
        }
        if (!ensurePermission(Action.LIST)) return
        listNow()
    }

    private fun listNow() {
        if (!AndroidBluetooth.isEnabled(this)) {
            devices = emptyList()
            renderList()
            screen.setStatus("Bluetooth desligado. Ligue o Bluetooth nas configurações do Android e tente de novo.")
            refreshSupport()
            return
        }
        devices = try {
            AndroidBluetooth.bondedDevices(this)
        } catch (exc: Exception) {
            antennaApp().diagnostics.report(
                DiagnosticsCategory.BLUETOOTH_PERMISSION,
                "ui.bluetooth_test",
                "Não foi possível listar os dispositivos Bluetooth pareados: ${exc.message}",
                exc,
            )
            screen.setStatus("Não foi possível listar os dispositivos Bluetooth: ${exc.message}")
            emptyList()
        }
        renderList()
        screen.setStatus(
            if (devices.isEmpty()) {
                "Nenhum dispositivo Bluetooth pareado. Pareie o módulo Bluetooth do analisador no Bluetooth " +
                    "do Android (PIN habitual 1234), ponha o MINI60S em PC Link e toque de novo."
            } else {
                "${devices.size} dispositivo(s) Bluetooth pareado(s). Escolha um dispositivo na lista ou " +
                    "toque em Testar conexão Bluetooth com o analizador."
            },
        )
        refreshSupport()
    }

    private fun testAll() {
        if (busy) return
        if (AndroidBluetooth.adapter(this) == null) {
            refreshSupport()
            screen.setStatus("Bluetooth não disponível neste aparelho. Use o cabo USB com OTG ou o simulador interno.")
            return
        }
        if (!ensurePermission(Action.TEST_ALL)) return
        startTestAllNow()
    }

    private fun startTestAllNow() {
        if (!AndroidBluetooth.isEnabled(this)) {
            screen.setStatus("Bluetooth desligado. Ligue o Bluetooth nas configurações do Android e tente de novo.")
            refreshSupport()
            return
        }
        val paired = try {
            AndroidBluetooth.bondedDevices(this)
        } catch (exc: Exception) {
            antennaApp().diagnostics.report(
                DiagnosticsCategory.BLUETOOTH_PERMISSION,
                "ui.bluetooth_test",
                "Não foi possível listar os dispositivos Bluetooth pareados: ${exc.message}",
                exc,
            )
            screen.setStatus("Não foi possível listar os dispositivos Bluetooth: ${exc.message}")
            return
        }
        if (paired.isEmpty()) {
            devices = emptyList()
            renderList()
            screen.setStatus(
                "Nenhum dispositivo Bluetooth pareado. Pareie o módulo Bluetooth do analisador no Bluetooth " +
                    "do Android (PIN habitual 1234), ponha o MINI60S em PC Link e toque de novo.",
            )
            return
        }
        busy = true
        results = emptyList()
        nextIndex = 0
        devices = paired
        renderList()
        antennaApp().diagnostics.event(
            DiagnosticsCategory.BLUETOOTH_CONNECT,
            "ui.bluetooth_test",
            "Teste de conexão Bluetooth iniciado para dispositivos pareados.",
        )
        screen.setStatus("Testando conexão Bluetooth com ${paired.size} dispositivo(s) pareado(s)… aguarde.")
        testNext()
    }

    private fun testNext() {
        if (nextIndex >= devices.size) {
            busy = false
            val summary = "Nenhum dispositivo Bluetooth pareado respondeu ao teste de protocolo do MINI60S/SARK100."
            screen.setStatus(
                "$summary Resultados: ${results.joinToString(" | ")}.\n\n" +
                    ConnectionAssistant.tipFor(DiagnosticsCategory.DEVICE_NOT_RECOGNIZED, summary),
            )
            renderList()
            return
        }
        val device = devices[nextIndex]
        nextIndex++
        val name = AndroidBluetooth.displayName(device)
        screen.setStatus("Testando conexão Bluetooth com $name… aguarde ($nextIndex de ${devices.size}).")
        antennaApp().controller.connectBluetooth(device) { info, error ->
            if (isFinishing || isDestroyed) return@connectBluetooth
            if (error == null && info != null) {
                busy = false
                results = results + "$name: conectado"
                screen.setStatus(describeConnected(name, info))
                refreshSupport()
                renderList()
            } else {
                val message = error ?: "falha desconhecida"
                results = results + "$name: $message"
                testNext()
            }
        }
    }

    private fun testDevice(device: BluetoothDevice) {
        if (busy) return
        if (AndroidBluetooth.adapter(this) == null) {
            refreshSupport()
            screen.setStatus("Bluetooth não disponível neste aparelho. Use o cabo USB com OTG ou o simulador interno.")
            return
        }
        if (!ensurePermission(Action.TEST_ONE, device)) return
        testDeviceNow(device)
    }

    private fun testDeviceNow(device: BluetoothDevice) {
        val name = AndroidBluetooth.displayName(device)
        busy = true
        renderList()
        antennaApp().diagnostics.event(
            DiagnosticsCategory.BLUETOOTH_CONNECT,
            "ui.bluetooth_test",
            "Teste de conexão Bluetooth iniciado para dispositivo pareado.",
        )
        screen.setStatus("Testando conexão Bluetooth com $name… aguarde.")
        antennaApp().controller.connectBluetooth(device) { info, error ->
            if (isFinishing || isDestroyed) return@connectBluetooth
            busy = false
            if (error != null) {
                val category = DiagnosticsCategory.classifyConnectError(error)
                screen.setStatus(
                    "Falha na conexão Bluetooth com $name: $error\n\n" +
                        ConnectionAssistant.tipFor(category, error),
                )
            } else {
                screen.setStatus(describeConnected(name, info ?: DeviceInfo(model = "MINI60S/SARK100 (PC Link)")))
            }
            refreshSupport()
            renderList()
        }
    }

    private fun describeConnected(name: String, info: DeviceInfo): String = buildString {
        append("Conectado por Bluetooth com $name: ${info.model}.\n")
        append(
            "Banner do aparelho: " +
                info.banner.ifBlank { "não recebido (pode ter sido enviado antes de abrir a conexão)" } + ".\n",
        )
        append("Firmware: ${info.firmware}.\n")
        append(
            "Modo: equipamento físico (Bluetooth, perfil SPP). O analisador está pronto para medir; " +
                "use Varredura ou o assistente de calibração.",
        )
    }

    private fun ensurePermission(action: Action, device: BluetoothDevice? = null): Boolean {
        if (AndroidBluetooth.hasConnectPermission(this)) return true
        pendingAction = action
        pendingDevice = device
        permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        return false
    }

    private fun onPermissionResult(granted: Boolean) {
        if (granted) {
            when (pendingAction) {
                Action.LIST -> {
                    pendingAction = Action.NONE
                    listNow()
                }
                Action.TEST_ALL -> {
                    pendingAction = Action.NONE
                    startTestAllNow()
                }
                Action.TEST_ONE -> {
                    pendingAction = Action.NONE
                    val device = pendingDevice
                    pendingDevice = null
                    if (device != null) testDeviceNow(device)
                }
                Action.NONE -> {}
            }
            return
        }
        busy = false
        pendingAction = Action.NONE
        pendingDevice = null
        antennaApp().diagnostics.report(
            DiagnosticsCategory.BLUETOOTH_PERMISSION,
            "ui.bluetooth_test",
            "Permissão Bluetooth negada na tela de teste de conexão Bluetooth.",
        )
        screen.setStatus(
            "Permissão de Bluetooth negada. Sem ela o Android não deixa listar nem testar os dispositivos " +
                "Bluetooth. Toque de novo e permita o acesso a dispositivos próximos.",
        )
        renderList()
    }

    private fun renderList() {
        listContainer.removeAllViews()
        for (device in devices) {
            val name = AndroidBluetooth.displayName(device)
            val label = TextView(this).apply {
                text = "Pareado: $name"
                isFocusable = true
                setPadding(0, dp(this@BluetoothTestActivity, 4), 0, 0)
            }
            listContainer.addView(label)
            val button = Button(this).apply {
                text = "Testar conexão Bluetooth: $name"
                isAllCaps = false
                contentDescription = "Testar conexão Bluetooth com $name"
                minHeight = dp(this@BluetoothTestActivity, 48)
                isEnabled = !busy
                setOnClickListener { testDevice(device) }
            }
            listContainer.addView(button)
        }
    }

    private fun openBluetoothSettings() {
        try {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        } catch (exc: Exception) {
            screen.setStatus("Não foi possível abrir as configurações de Bluetooth: ${exc.message}")
        }
    }
}
