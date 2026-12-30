package br.org.antennalab

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import br.org.antennalab.ui.BluetoothTestActivity
import br.org.antennalab.ui.CalibrationAssistantActivity
import br.org.antennalab.ui.ConnectionActivity
import br.org.antennalab.ui.ConnectionAssistantActivity
import br.org.antennalab.ui.DiagnosticsActivity
import br.org.antennalab.ui.HistoryActivity
import br.org.antennalab.ui.MainActivity
import br.org.antennalab.ui.MarkersActivity
import br.org.antennalab.ui.ResultsActivity
import br.org.antennalab.ui.SettingsActivity
import br.org.antennalab.ui.SweepActivity
import br.org.antennalab.ui.ToolsActivity
import br.org.antennalab.ui.UpdateActivity
import br.org.antennalab.ui.dp
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifica requisitos básicos de acessibilidade em todas as telas:
 * todo controle clicável tem rótulo (texto ou descrição para o TalkBack)
 * e altura mínima de toque de 48 dp. A revisão com TalkBack em aparelho real
 * continua necessária; este teste cobre apenas a estrutura das telas.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class AccessibilityUiTest {

    @Before
    fun setUp() {
        prepareDeviceForUiTests()
    }

    @Test
    fun todasAsTelasTemControlesRotuladosEAlvosDeToque() {
        val activities = listOf(
            MainActivity::class.java,
            ConnectionActivity::class.java,
            BluetoothTestActivity::class.java,
            ConnectionAssistantActivity::class.java,
            SweepActivity::class.java,
            CalibrationAssistantActivity::class.java,
            ResultsActivity::class.java,
            MarkersActivity::class.java,
            HistoryActivity::class.java,
            ToolsActivity::class.java,
            DiagnosticsActivity::class.java,
            UpdateActivity::class.java,
            SettingsActivity::class.java,
        )
        for (cls in activities) {
            ActivityScenario.launch(cls).use { scenario ->
                scenario.onActivity { activity ->
                    val problems = ArrayList<String>()
                    val minHeight = dp(activity, 48) - 1
                    fun visit(view: View) {
                        if (view.visibility == View.VISIBLE && view.isShown && view.isClickable) {
                            val label = view.contentDescription?.toString()?.takeIf { it.isNotBlank() }
                                ?: (view as? TextView)?.text?.toString()?.takeIf { it.isNotBlank() }
                            if (label == null) {
                                problems.add("${view.javaClass.simpleName} sem rótulo para o TalkBack")
                            }
                            if (view.height < minHeight) {
                                problems.add("${view.javaClass.simpleName} \"${label ?: ""}\" com ${view.height}px de altura (mínimo 48dp)")
                            }
                        }
                        if (view is ViewGroup) {
                            for (i in 0 until view.childCount) visit(view.getChildAt(i))
                        }
                    }
                    visit(activity.window.decorView)
                    assertTrue("${cls.simpleName}: $problems", problems.isEmpty())
                }
            }
        }
    }
}
