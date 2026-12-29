package br.org.antennalab

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice

/**
 * Prepara o emulador antes de cada teste de interface:
 * - suprime diálogos de erro/ANR do sistema que roubam o foco da janela;
 * - desliga animações;
 * - acorda a tela, remove o bloqueio e fecha diálogos de sistema abertos.
 */
fun prepareDeviceForUiTests() {
    try {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.executeShellCommand("settings put global hide_error_dialogs 1")
        device.executeShellCommand("settings put global window_animation_scale 0")
        device.executeShellCommand("settings put global transition_animation_scale 0")
        device.executeShellCommand("settings put global animator_duration_scale 0")
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        device.executeShellCommand("input keyevent 82")
        for (label in listOf(
            "Wait",
            "Esperar",
            "Close app",
            "Fechar app",
            "Restart app",
            "Reiniciar app",
            "OK",
        )) {
            val obj = device.findObject(By.text(label))
            if (obj != null && obj.isEnabled) {
                try {
                    obj.click()
                } catch (_: Exception) {
                }
                break
            }
        }
        device.waitForIdle(1_000)
    } catch (_: Exception) {
    }
}
