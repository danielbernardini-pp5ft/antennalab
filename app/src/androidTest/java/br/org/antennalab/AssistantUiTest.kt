package br.org.antennalab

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
import br.org.antennalab.ui.CalibrationAssistantActivity
import br.org.antennalab.ui.ConnectionAssistantActivity
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Testes instrumentados dos assistentes de conexão e de calibração.
 * Usam o simulador; NÃO comprovam o funcionamento com o MINI60S físico.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class AssistantUiTest {

    private lateinit var app: AntennaLabApp
    private lateinit var device: UiDevice

    @Before
    fun setUp() {
        prepareDeviceForUiTests()
        app = ApplicationProvider.getApplicationContext()
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        app.controller.disconnect()
        app.diagnostics.clearAllReports()
    }

    @Test
    fun assistenteDeConexaoOrientaPassosEConectaSimulador() {
        ActivityScenario.launch(ConnectionAssistantActivity::class.java).use {
            waitForText("Passo 1 de 5")
            waitForText("Waiting Link")
            clickButton("O LCD mostra Waiting Link — continuar")
            waitForText("Passo 2 de 5")
            clickButton("Já conectei o cabo — verificar dispositivos USB")
            waitForText("Passo 3 de 5")
            clickButton("Usar o simulador (sem hardware)")
            waitForText("Passo 4 de 5", 15_000)
            waitForText("Conexão confirmada")
            waitForText("SIMULAÇÃO")
            clickButton("Continuar")
            waitForText("Passo 5 de 5")
            waitForText("Conexão concluída")
            waitForText("Abrir Varredura")
        }
        assertTrue(app.controller.isConnected)
        assertTrue(app.controller.isSimulated)
    }

    @Test
    fun assistenteDeCalibracaoAvisaENaoInventaCalibracaoPeloApp() {
        ActivityScenario.launch(CalibrationAssistantActivity::class.java).use {
            waitForText("Passo 1 de 7")
            waitForText("NÃO calibra")
            clickButton("Entendi — ver as cargas necessárias")
            waitForText("Passo 2 de 7")
            waitForText("274 Ω")
            clickButton("Já tenho as cargas separadas — continuar")
            waitForText("Passo 3 de 7")
            waitForText("CALIBRATION")
            clickButton("O LCD está pedindo uma carga — continuar")
            waitForText("Passo 4 de 7")
            waitForText("Done")
            clickButton("Terminei as cargas e o LCD indicou o fim — continuar")
            waitForText("Passo 5 de 7")
            clickButton("Concluir por aqui")
            waitForText("Passo 7 de 7")
            waitForText("Calibração concluída")
        }
    }

    @Test
    fun assistenteDeCalibracaoConfereCarga50OhmNoSimulador() {
        connectSimulatorBlocking()
        ActivityScenario.launch(CalibrationAssistantActivity::class.java).use {
            waitForText("Passo 1 de 7")
            clickButton("Entendi — ver as cargas necessárias")
            waitForText("Passo 2 de 7")
            clickButton("Já tenho as cargas separadas — continuar")
            waitForText("Passo 3 de 7")
            clickButton("O LCD está pedindo uma carga — continuar")
            waitForText("Passo 4 de 7")
            clickButton("Terminei as cargas e o LCD indicou o fim — continuar")
            waitForText("Passo 5 de 7")
            clickButton("Vou verificar com carga de 50 Ω no app")
            waitForText("Passo 6 de 7")
            waitForText("MODO SIMULAÇÃO")
            clickButton("Medir carga de 50 Ω agora")
            waitForText("Dentro do esperado", 15_000)
            clickButton("Registrar resultado no diagnóstico")
            waitForText("guardado no diagnóstico")
            onView(withText("Concluir")).perform(scrollTo(), click())
            waitForText("Passo 7 de 7")
        }
        assertTrue(app.diagnostics.reportCount() >= 1)
        assertTrue(app.diagnostics.listReports().any { it.report.module == "ui.calibration_assistant" })
    }

    private fun connectSimulatorBlocking() {
        val latch = CountDownLatch(1)
        var failure: String? = null
        app.controller.connectSimulator { _, error ->
            failure = error
            latch.countDown()
        }
        assertTrue("Simulador não conectou a tempo", latch.await(15, TimeUnit.SECONDS))
        assertTrue("Falha ao conectar o simulador: $failure", failure == null)
    }

    private fun clickButton(text: String) {
        onView(withText(text)).perform(scrollTo(), click())
    }

    private fun waitForText(text: String, timeoutMs: Long = 10_000) {
        val found = device.wait(Until.hasObject(By.textContains(text)), timeoutMs)
        assertTrue("Texto não encontrado em $timeoutMs ms: \"$text\"", found)
    }
}
