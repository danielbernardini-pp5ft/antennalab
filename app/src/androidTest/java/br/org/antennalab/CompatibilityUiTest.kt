package br.org.antennalab

import android.os.Build
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import br.org.antennalab.diagnostics.ReportFormat
import br.org.antennalab.diagnostics.ReportStatus
import br.org.antennalab.ui.DiagnosticsActivity
import br.org.antennalab.ui.SweepActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Testes instrumentados de compatibilidade e diagnóstico no emulador Android.
 * Não usam hardware físico.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class CompatibilityUiTest {

    private lateinit var app: AntennaLabApp
    private lateinit var device: UiDevice

    @Before
    fun setUp() {
        prepareDeviceForUiTests()
        app = ApplicationProvider.getApplicationContext()
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        app.diagnostics.clearAllReports()
    }

    @Test
    fun rotacaoMantemCamposPreenchidosNaVarredura() {
        ActivityScenario.launch(SweepActivity::class.java).use {
            onView(withContentDescription("Frequência inicial em MHz")).perform(scrollTo(), replaceText("14"), closeSoftKeyboard())
            try {
                device.executeShellCommand("settings put system accelerometer_rotation 0")
                device.executeShellCommand("settings put system user_rotation 1")
                SystemClock.sleep(1_500)
                device.waitForIdle()
                onView(withContentDescription("Frequência inicial em MHz")).check(matches(withText("14")))
            } finally {
                device.executeShellCommand("settings put system user_rotation 0")
                device.executeShellCommand("settings put system accelerometer_rotation 1")
                SystemClock.sleep(800)
            }
        }
    }

    @Test
    fun relatorioIdentificaAparelhoAndroidEUsbHost() {
        val report = app.diagnostics.createReport(
            category = "manual_report",
            module = "feature.diagnostics",
            description = "Teste instrumentado do diagnóstico no emulador.",
            simulatedFlag = true,
        )
        try {
            assertEquals(Build.MANUFACTURER ?: "", report.deviceManufacturer)
            assertTrue(report.deviceModel.contains(Build.MODEL))
            assertEquals(Build.VERSION.SDK_INT, report.sdkInt)
            assertEquals(Build.VERSION.RELEASE ?: "", report.androidRelease)
            assertTrue("Arquiteturas devem ser preenchidas", report.abis.isNotBlank())
            assertTrue("USB Host deve ser informado", report.usbHostSupported.isNotBlank())
            assertTrue("O relatório simulado deve estar marcado", report.simulated)
            val stored = app.diagnostics.listReports().firstOrNull { it.report.id == report.id }
            assertNotNull("O relatório deve ficar na fila local", stored)
            assertEquals(ReportStatus.PENDING, stored!!.state.status)

            val preview = ReportFormat.preview(report, stored.state)
            assertTrue(preview.contains(Build.MODEL))
            assertTrue(preview.contains("SIMULAÇÃO"))
            assertTrue(preview.contains("manual_report"))
            assertTrue(preview.contains("Aguardando envio"))

            app.diagnostics.deleteReport(report.id)
            assertTrue(app.diagnostics.listReports().none { it.report.id == report.id })
        } finally {
            app.diagnostics.deleteReport(report.id)
        }
    }

    @Test
    fun telaDiagnosticoGeraPreviaEApagaRelatorios() {
        ActivityScenario.launch(DiagnosticsActivity::class.java).use {
            onView(withText("Gerar relatório manual (ver antes de enviar)")).perform(scrollTo(), click())
            assertTrue(
                "A prévia do relatório deve abrir",
                device.wait(Until.hasObject(By.text("Fechar")), 5_000),
            )
            assertTrue(device.wait(Until.hasObject(By.text("Enviar agora")), 2_000))
            onView(withText("Fechar")).perform(click())
            assertTrue("O relatório manual deve ser guardado", app.diagnostics.reportCount() >= 1)

            onView(withText("Apagar todos os relatórios locais")).perform(scrollTo(), click())
            assertTrue(device.wait(Until.hasObject(By.text("Apagar todos")), 5_000))
            onView(withText("Apagar todos")).perform(click())
            assertEquals(0, app.diagnostics.reportCount())
        }
    }

    @Test
    fun verificacaoDeAssinaturaAceitaOProprioApk() {
        val apk = File(app.applicationInfo.sourceDir)
        assertTrue("APK instalado deve existir", apk.exists())
        assertNull(
            "O APK do próprio aplicativo deve ser compatível com a versão instalada",
            app.updater.verifyApkSignature(apk),
        )
    }

    @Test
    fun telaPrincipalExibeEstadoEAtualizacaoSemErros() {
        ActivityScenario.launch(br.org.antennalab.ui.MainActivity::class.java).use {
            onView(withText("Conexão")).perform(scrollTo()).check(matches(isDisplayed()))
            onView(withText("Diagnóstico")).perform(scrollTo()).check(matches(isDisplayed()))
        }
    }
}
