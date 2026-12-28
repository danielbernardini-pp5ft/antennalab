package br.org.antennalab

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice

/**
 * Acorda a tela, remove o bloqueio de tela e fecha diálogos do sistema que
 * aparecem no emulador (por exemplo, "System UI isn't responding") e roubam o foco.
 */
fun prepareDeviceForUiTests() {
    try {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.wakeUp()
        device.executeShellCommand("wm dismiss-keyguard")
        device.executeShellCommand("input keyevent 82")
        for (label in listOf("Wait", "Esperar", "Close app", "Fechar app", "OK")) {
            val obj = device.findObject(By.text(label))
            if (obj != null && obj.isEnabled) {
                try {
                    obj.click()
                } catch (_: Exception) {
                }
                break
            }
        }
        device.waitForIdle()
    } catch (_: Exception) {
    }
}
