package br.org.antennalab

import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import br.org.antennalab.ui.BluetoothTestActivity
import br.org.antennalab.ui.ConnectionActivity
import org.hamcrest.Description
import org.hamcrest.TypeSafeMatcher
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Teste instrumentado da tela de conexão Bluetooth no emulador.
 * O emulador não tem módulo Bluetooth do MINI60S; o teste verifica a tela e o
 * caminho de "Bluetooth indisponível" sem travar. NÃO comprova hardware real.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BluetoothUiTest {

    private lateinit var app: AntennaLabApp

    @Before
    fun setUp() {
        prepareDeviceForUiTests()
        app = ApplicationProvider.getApplicationContext()
        app.controller.disconnect()
    }

    @Test
    fun telaDeTesteBluetoothExplicaUsoEVerificaSemTravamento() {
        ActivityScenario.launch(BluetoothTestActivity::class.java).use {
            waitForText("Conexão Bluetooth com o analizador")
            waitForText("Testar conexão Bluetooth com o analizador")
            onView(withText("Verificar dispositivos Bluetooth pareados")).perform(scrollTo(), click())
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            val expected = device.wait(Until.hasObject(By.textContains("Bluetooth não disponível")), 3_000) ||
                device.wait(Until.hasObject(By.textContains("Nenhum dispositivo Bluetooth pareado")), 1_000) ||
                device.wait(Until.hasObject(By.textContains("Bluetooth desligado")), 1_000) ||
                device.wait(Until.hasObject(By.textContains("Permitir")), 1_000) ||
                device.wait(Until.hasObject(By.textContains("Allow")), 1_000)
            assertTrue("A tela deve explicar o estado do Bluetooth no emulador.", expected)
        }
    }

    @Test
    fun telaDeConexaoMostraASecaoDeConexaoBluetooth() {
        ActivityScenario.launch(ConnectionActivity::class.java).use {
            onView(withText("Conexão Bluetooth com o analizador (módulo opcional)")).perform(scrollTo())
            onView(withText("Atualizar dispositivos Bluetooth pareados")).perform(scrollTo())
            val states = listOf(
                "Bluetooth não disponível",
                "Bluetooth ligado",
                "Bluetooth desligado",
                "Permissão de Bluetooth",
            )
            var found = false
            for (part in states) {
                try {
                    onView(textContains(part)).perform(scrollTo())
                    found = true
                    break
                } catch (_: Throwable) {
                }
            }
            assertTrue("A tela Conexão deve explicar o estado do Bluetooth.", found)
        }
    }

    private fun textContains(part: String) = object : TypeSafeMatcher<View>() {
        override fun describeTo(description: Description) {
            description.appendText("texto contendo \"$part\"")
        }

        override fun matchesSafely(view: View): Boolean =
            view is TextView && view.text?.toString()?.contains(part) == true
    }

    private fun waitForText(text: String, timeoutMs: Long = 10_000) {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val found = device.wait(Until.hasObject(By.textContains(text)), timeoutMs)
        assertTrue("Texto não encontrado em $timeoutMs ms: \"$text\"", found)
    }
}
