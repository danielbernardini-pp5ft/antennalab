package br.org.antennalab.ui

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.BuildConfig

class MainActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var connectionText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "AntennaLab — RF & Antenna Analyzer", showBack = false)
        connectionText = screen.addText("", focusable = true)
        screen.addText("Versão ${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE})")

        screen.addButton("Conexão") { open(ConnectionActivity::class.java) }
        screen.addButton("Varredura") { open(SweepActivity::class.java) }
        screen.addButton("Resultados") { open(ResultsActivity::class.java) }
        screen.addButton("Marcadores") { open(MarkersActivity::class.java) }
        screen.addButton("Histórico") { open(HistoryActivity::class.java) }
        screen.addButton("Ferramentas") { open(ToolsActivity::class.java) }
        screen.addButton("Diagnóstico") { open(DiagnosticsActivity::class.java) }
        screen.addButton("Atualização") { open(UpdateActivity::class.java) }
        screen.addButton("Configurações") { open(SettingsActivity::class.java) }

        screen.attach()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun updateStatus() {
        val app = antennaApp()
        val controller = app.controller
        val info = controller.info
        val status = when {
            controller.isConnected && controller.isSimulated ->
                "Conectado ao SIMULADOR (${info?.model ?: "MINI60S"}). Os dados NÃO vêm do equipamento físico."
            controller.isConnected ->
                "Conectado por USB: ${info?.model ?: "MINI60S/SARK100"}."
            else ->
                "Desconectado. Abra Conexão para conectar o MINI60S ou usar o simulador."
        }
        connectionText.text = status
    }

    private fun open(cls: Class<*>) {
        startActivity(Intent(this, cls))
    }
}
