package br.org.antennalab

import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import br.org.antennalab.ui.ConnectionActivity
import br.org.antennalab.ui.HistoryActivity
import br.org.antennalab.ui.MarkersActivity
import br.org.antennalab.ui.ResultsActivity
import br.org.antennalab.ui.SweepActivity
import org.hamcrest.Matchers.anything
import org.hamcrest.Matchers.containsString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Fluxo de ponta a ponta com o SIMULADOR na interface real.
 * Atenção: estes testes não usam hardware e não comprovam o funcionamento com o MINI60S físico.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SimulatorUiTest {

    private lateinit var app: AntennaLabApp

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.controller.disconnect()
        File(app.filesDir, "measurements").listFiles()?.forEach { it.delete() }
    }

    @Test
    fun simuladorExecutaVarreduraESalvaHistorico() {
        ActivityScenario.launch(ConnectionActivity::class.java).use {
            onView(withText("Conectar simulador (sem hardware)")).perform(scrollTo(), click())
            waitForText("Conectado ao SIMULADOR", 10_000)
            onView(withText(containsString("Modo: SIMULAÇÃO"))).perform(scrollTo()).check(matches(isDisplayed()))
        }
        assertTrue(app.controller.isConnected)
        assertTrue(app.controller.isSimulated)

        ActivityScenario.launch(SweepActivity::class.java).use {
            waitForText("MODO SIMULAÇÃO ATIVO", 5_000)
            onView(withText("Iniciar varredura")).perform(scrollTo(), click())
            waitForText("SIMULAÇÃO concluída", 20_000)
            onView(withText("Abrir resultados da última varredura")).perform(scrollTo()).check(matches(isEnabled()))
        }

        val latest = app.history.latest()
        assertNotNull("A varredura simulada deve salvar no histórico.", latest)
        latest!!
        assertTrue(latest.simulated)
        assertTrue(latest.completed)
        assertEquals(12, latest.points.size)

        ActivityScenario.launch(ResultsActivity::class.java).use {
            waitForText("ORIGEM: SIMULAÇÃO", 5_000)
            onView(withText(containsString("Reatância: apenas módulo"))).perform(scrollTo()).check(matches(anything()))
            onView(withText("Recalcular análise")).perform(scrollTo(), click())
            waitForText("Reatância: apenas módulo", 5_000)
        }

        ActivityScenario.launch(MarkersActivity::class.java).use {
            waitForText("Nenhum marcador nesta medição", 5_000)
            onView(withText("Adicionar marcador na ressonância (menor ROE)")).perform(scrollTo(), click())
            waitForText("Marcador M1 criado", 5_000)
        }
        val withMarker = app.history.latest()
        assertEquals(1, withMarker?.markers?.size)

        ActivityScenario.launch(HistoryActivity::class.java).use {
            waitForText("1 medição(ões) no histórico", 5_000)
            onView(withText(containsString("SIMULAÇÃO."))).perform(scrollTo()).check(matches(anything()))
        }
    }

    private fun waitForText(text: String, timeoutMs: Long) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        var lastError: Throwable? = null
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(withText(containsString(text))).check(matches(anything()))
                return
            } catch (exc: Throwable) {
                lastError = exc
                SystemClock.sleep(200)
            }
        }
        throw AssertionError("Texto não encontrado em ${timeoutMs} ms: \"$text\"", lastError)
    }
}
