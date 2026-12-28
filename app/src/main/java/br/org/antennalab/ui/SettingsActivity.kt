package br.org.antennalab.ui

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.BuildConfig
import br.org.antennalab.diagnostics.DiagnosticsUploadJobService
import br.org.antennalab.updater.UpdateJobService

class SettingsActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var infoView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Configurações")
        val app = antennaApp()
        screen.addCheckBox(
            "Verificar atualizações automaticamente (a cada 12 horas)",
            app.settings.updateAutoCheck,
        ) { checked ->
            app.settings.updateAutoCheck = checked
            UpdateJobService.schedulePeriodic(app, checked)
            screen.setStatus(if (checked) "Verificação automática ligada." else "Verificação automática desligada.")
        }
        screen.addCheckBox(
            "Enviar diagnósticos automaticamente (opt-in)",
            app.settings.diagnosticsAutoSend,
        ) { checked ->
            app.settings.diagnosticsAutoSend = checked
            DiagnosticsUploadJobService.schedule(app, checked)
            if (checked) DiagnosticsUploadJobService.scheduleNow(app)
            screen.setStatus(if (checked) "Envio automático de diagnósticos ligado." else "Envio automático de diagnósticos desligado.")
        }
        screen.addButton("Abrir Diagnóstico") { startActivity(Intent(this, DiagnosticsActivity::class.java)) }
        screen.addButton("Abrir Atualização") { startActivity(Intent(this, UpdateActivity::class.java)) }
        screen.addHeading("Sobre")
        infoView = screen.addText("", focusable = true)
        screen.attach()
    }

    override fun onResume() {
        super.onResume()
        val app = antennaApp()
        val endpoint = BuildConfig.DIAGNOSTICS_ENDPOINT
        infoView.text = buildString {
            append("AntennaLab — RF & Antenna Analyzer.\n")
            append("Versão ${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE}), compilada em ${BuildConfig.BUILD_DATE}.\n")
            append("Identificador do aplicativo: ${BuildConfig.APPLICATION_ID}.\n")
            append("Equipamento inicial: MINI60S HF Antenna Analyzer, 1 a 60 MHz, protocolo PC Link do SARK100.\n")
            append("Limites conhecidos: o MINI60S não fornece sinal da reatância, S11 complexo, S21, calibração pelo aplicativo, bateria ou cartão SD. O aparelho precisa ser colocado manualmente em PC Link.\n")
            append("Identificador aleatório da instalação: ${app.settings.installationId}.\n")
            append("Serviço de diagnóstico: ${if (endpoint.isBlank()) "não configurado neste build" else endpoint}.\n")
            append("Privacidade: o aplicativo não envia credenciais, não envia arquivos do usuário e filtra tokens, e-mails e caminhos pessoais dos relatórios.\n")
            append("Projeto independente do VNA Acessível.\n")
        }
    }
}
