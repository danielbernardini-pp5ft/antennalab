package br.org.antennalab.ui

import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.BuildConfig
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.diagnostics.DiagnosticsUploadJobService
import br.org.antennalab.diagnostics.ReportFormat
import br.org.antennalab.diagnostics.ReportStatus
import br.org.antennalab.diagnostics.StoredReport
import br.org.antennalab.diagnostics.UploadSummary

class DiagnosticsActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var infoView: TextView
    private lateinit var reportsContainer: LinearLayout
    private lateinit var eventsView: TextView
    private var uploading = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Diagnóstico")
        screen.addText(
            "O Diagnóstico registra informações do aplicativo, do aparelho Android, do USB e do " +
                "protocolo para investigar problemas. Dados pessoais, senhas e tokens são filtrados " +
                "antes de gravar ou enviar. O envio automático é opcional e fica desligado por padrão. " +
                "Você pode ver o relatório completo antes de enviar.",
        )
        infoView = screen.addText("", focusable = true)
        screen.addCheckBox("Enviar diagnósticos automaticamente (opt-in)", antennaApp().settings.diagnosticsAutoSend) { checked ->
            val app = antennaApp()
            app.settings.diagnosticsAutoSend = checked
            DiagnosticsUploadJobService.schedule(app, checked)
            if (checked) DiagnosticsUploadJobService.scheduleNow(app)
            app.diagnostics.event("diagnostics_auto", "feature.diagnostics", "Envio automático: ${if (checked) "ligado" else "desligado"}.")
            screen.setStatus(if (checked) "Envio automático ligado." else "Envio automático desligado.")
        }
        screen.addButton("Gerar relatório manual (ver antes de enviar)") { generateManualReport() }
        screen.addButton("Enviar relatórios pendentes agora") { uploadPending() }
        screen.addButton("Atualizar lista") { refresh() }
        screen.addButton("Remover relatórios já enviados") {
            antennaApp().diagnostics.clearSentReports()
            screen.setStatus("Relatórios já enviados removidos.")
            refresh()
        }
        screen.addButton("Apagar todos os relatórios locais") { confirmDeleteAll() }
        screen.addHeading("Relatórios")
        reportsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        screen.addView(reportsContainer)
        screen.addHeading("Eventos recentes")
        eventsView = screen.addText("", focusable = true)
        screen.attach()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val app = antennaApp()
        val diag = app.diagnostics
        val endpoint = BuildConfig.DIAGNOSTICS_ENDPOINT
        infoView.text = buildString {
            append("Aplicativo: AntennaLab ${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE}), compilado em ${BuildConfig.BUILD_DATE}.\n")
            append("Aparelho: ${Build.MANUFACTURER} ${Build.MODEL}.\n")
            append("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}).\n")
            append("Arquiteturas: ${Build.SUPPORTED_ABIS.joinToString(", ")}.\n")
            append("Suporte a USB Host (OTG): ${diag.usbHostSupportText()}.\n")
            append("Primeira inicialização: ${ReportFormat.isoUtc(app.settings.firstLaunchMs)}.\n")
            append("Última abertura: ${ReportFormat.isoUtc(app.settings.lastOpenMs)}.\n")
            append("Identificador da instalação (aleatório): ${app.settings.installationId}.\n")
            append("Estado: ${if (app.controller.isConnected) (if (app.controller.isSimulated) "conectado ao simulador" else "conectado por USB") else "desconectado"}.\n")
            append("Serviço de diagnóstico: ${if (endpoint.isBlank()) "não configurado neste build (relatórios ficam guardados no aparelho)" else endpoint}.\n")
            append("Envio automático: ${if (app.settings.diagnosticsAutoSend) "ligado" else "desligado"}.")
        }
        val reports = diag.listReports()
        reportsContainer.removeAllViews()
        if (reports.isEmpty()) {
            reportsContainer.addView(TextView(this).apply {
                text = "Nenhum relatório guardado."
                isFocusable = true
            })
        }
        screen.setStatus(
            if (reports.isEmpty()) "Nenhum relatório guardado."
            else "${reports.size} relatório(s) guardado(s); ${diag.pendingCount()} aguardando envio.",
        )
        for (stored in reports) {
            val r = stored.report
            val whenText = ReportFormat.isoUtc(r.createdAtMs)
            val summary = TextView(this).apply {
                text = buildString {
                    append("$whenText. Categoria: ${r.category}. Módulo: ${r.module}. ")
                    append("${r.description.take(160)}. ")
                    append("Simulado: ${if (r.simulated) "sim" else "não"}. ")
                    append("Estado: ${ReportFormat.statusText(stored.state)}.")
                    if (stored.state.issueUrl.isNotBlank()) append(" Endereço: ${stored.state.issueUrl}.")
                }
                isFocusable = true
                isFocusableInTouchMode = true
                textSize = 15f
                minHeight = dp(this@DiagnosticsActivity, 48)
                setPadding(0, dp(this@DiagnosticsActivity, 6), 0, 0)
            }
            reportsContainer.addView(summary)
            reportsContainer.addView(makeSmallButton("Ver relatório de $whenText") { showReportPreview(stored) })
            reportsContainer.addView(makeSmallButton("Enviar relatório de $whenText agora") { sendSingleReport(stored) })
            reportsContainer.addView(makeSmallButton("Apagar relatório de $whenText") { confirmDelete(stored) })
        }
        val events = diag.recentEvents(12)
        eventsView.text = if (events.isEmpty()) "Sem eventos." else events.joinToString("\n") {
            "${ReportFormat.isoUtc(it.timestampMs)} [${it.type}] ${it.message.take(160)}"
        }
    }

    private fun makeSmallButton(text: String, onClick: () -> Unit): android.widget.Button =
        android.widget.Button(this).apply {
            this.text = text
            isAllCaps = false
            minHeight = dp(this@DiagnosticsActivity, 48)
            setOnClickListener { onClick() }
        }

    private fun showReportPreview(stored: StoredReport) {
        val preview = ReportFormat.preview(stored.report, stored.state)
        val textView = TextView(this).apply {
            text = preview
            textSize = 14f
            isFocusable = true
            setTextIsSelectable(true)
            setPadding(dp(this@DiagnosticsActivity, 16), dp(this@DiagnosticsActivity, 8), dp(this@DiagnosticsActivity, 16), dp(this@DiagnosticsActivity, 8))
        }
        val scroll = ScrollView(this).apply {
            addView(textView, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val builder = AlertDialog.Builder(this)
            .setTitle("Relatório ${stored.report.id.take(8)}")
            .setView(scroll)
            .setNegativeButton("Fechar", null)
        if (stored.state.status != ReportStatus.SENT) {
            builder.setPositiveButton("Enviar agora") { _, _ -> sendSingleReport(stored) }
        }
        builder.show()
    }

    private fun generateManualReport() {
        val app = antennaApp()
        val report = app.diagnostics.createReport(
            category = "manual_report",
            module = "feature.diagnostics",
            description = "Relatório manual gerado pelo usuário. Estado da conexão: " +
                (if (app.controller.isConnected) (if (app.controller.isSimulated) "simulador" else "USB") else "desconectado") + ".",
            simulatedFlag = app.controller.isSimulated,
        )
        screen.setStatus("Relatório manual gerado. Veja abaixo e escolha se deseja enviar.")
        refresh()
        val stored = app.diagnostics.listReports().firstOrNull { it.report.id == report.id }
        if (stored != null) showReportPreview(stored)
    }

    private fun sendSingleReport(stored: StoredReport) {
        if (uploading) return
        uploading = true
        screen.setStatus("Enviando relatório…")
        Thread {
            val summary = try {
                antennaApp().diagnostics.uploadReport(stored.report.id)
            } catch (exc: Exception) {
                uploadSummaryForError(exc)
            }
            runOnUiThread {
                uploading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                screen.setStatus(uploadResultText(summary))
                refresh()
            }
        }.start()
    }

    private fun runUpload(forceAll: Boolean) {
        if (uploading) return
        uploading = true
        screen.setStatus("Enviando relatórios…")
        Thread {
            val app = antennaApp()
            val summary = try {
                app.diagnostics.uploadPending(forceAll)
            } catch (exc: Exception) {
                app.diagnostics.event(
                    DiagnosticsCategory.DIAGNOSTICS_UPLOAD,
                    "feature.diagnostics",
                    "Falha inesperada no envio: ${exc.message}",
                )
                UploadSummary(0, 1, exc.message ?: "erro desconhecido")
            }
            runOnUiThread {
                uploading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                val text = when {
                    summary.message.startsWith("Serviço") -> summary.message
                    summary.sent > 0 && summary.failed == 0 -> "Relatórios enviados: ${summary.sent}."
                    summary.sent > 0 -> "Relatórios enviados: ${summary.sent}; falhas: ${summary.failed}. ${summary.message}"
                    summary.failed > 0 -> "Nenhum relatório enviado; falhas: ${summary.failed}. ${summary.message}"
                    else -> "Nenhum relatório pendente para enviar neste momento."
                }
                screen.setStatus(text)
                refresh()
            }
        }.start()
    }

    private fun uploadSummaryForError(exc: Exception): UploadSummary {
        antennaApp().diagnostics.event(
            DiagnosticsCategory.DIAGNOSTICS_UPLOAD,
            "feature.diagnostics",
            "Falha inesperada no envio: ${exc.message}",
        )
        return UploadSummary(0, 1, exc.message ?: "erro desconhecido")
    }

    private fun uploadResultText(summary: UploadSummary): String = when {
        summary.message.startsWith("Serviço") || summary.message.startsWith("Relatório não") -> summary.message
        summary.sent > 0 && summary.failed == 0 -> "Relatório enviado."
        summary.failed > 0 -> "Falha no envio: ${summary.message}. O relatório continua guardado para tentar de novo."
        else -> "Nenhum envio realizado."
    }

    private fun uploadPending() {
        runUpload(forceAll = true)
    }

    private fun confirmDelete(stored: StoredReport) {
        AlertDialog.Builder(this)
            .setTitle("Apagar relatório")
            .setMessage("Apagar o relatório de ${ReportFormat.isoUtc(stored.report.createdAtMs)}? Esta ação não pode ser desfeita.")
            .setPositiveButton("Apagar") { _, _ ->
                antennaApp().diagnostics.deleteReport(stored.report.id)
                screen.setStatus("Relatório apagado.")
                refresh()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmDeleteAll() {
        val count = antennaApp().diagnostics.reportCount()
        if (count == 0) {
            screen.setStatus("Nenhum relatório guardado para apagar.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Apagar todos os relatórios")
            .setMessage("Apagar todos os $count relatório(s) guardados neste aparelho? Relatórios já enviados continuam no GitHub. Esta ação não pode ser desfeita.")
            .setPositiveButton("Apagar todos") { _, _ ->
                antennaApp().diagnostics.clearAllReports()
                screen.setStatus("Todos os relatórios locais foram apagados.")
                refresh()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
