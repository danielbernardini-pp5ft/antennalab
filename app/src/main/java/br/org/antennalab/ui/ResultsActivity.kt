package br.org.antennalab.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.data.MeasurementCodec
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.diagnostics.ReportFormat
import br.org.antennalab.domain.Analyzer
import br.org.antennalab.domain.Formatting
import br.org.antennalab.domain.Measurement
import br.org.antennalab.domain.RfMath

class ResultsActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var originView: TextView
    private lateinit var metaView: TextView
    private lateinit var analysisView: TextView
    private lateinit var limitEdit: EditText
    private lateinit var pointsContainer: LinearLayout
    private var measurement: Measurement? = null
    private var pendingExport: String? = null
    private var pendingContent: String = ""

    private val createCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        writeExport(it)
    }
    private val createTxt = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) {
        writeExport(it)
    }
    private val createJson = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        writeExport(it)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Resultados")
        originView = screen.addText("", focusable = true)
        metaView = screen.addText("", focusable = true)
        screen.addHeading("Análise")
        screen.addText(
            "A ressonância é o ponto de menor ROE. A largura de banda é a região contínua abaixo do limite. " +
                "Resultados calculados a partir dos pontos medidos; a precisão depende do passo.",
        )
        limitEdit = screen.addInput("Limite de ROE para largura de banda", "2.0", "Exemplo: 2.0")
        screen.addButton("Recalcular análise") { renderAnalysis() }
        analysisView = screen.addText("", focusable = true)
        screen.addHeading("Exportar")
        screen.addButton("Exportar CSV") { startExport("csv") }
        screen.addButton("Exportar TXT") { startExport("txt") }
        screen.addButton("Exportar JSON") { startExport("json") }
        screen.addButton("Marcadores desta medição") {
            val id = measurement?.id ?: return@addButton
            startActivity(Intent(this, MarkersActivity::class.java).putExtra(EXTRA_MEASUREMENT_ID, id))
        }
        screen.addHeading("Pontos medidos")
        pointsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        screen.addView(pointsContainer)
        screen.attach()
    }

    override fun onResume() {
        super.onResume()
        loadMeasurement()
    }

    private fun loadMeasurement() {
        val app = antennaApp()
        val id = intent.getStringExtra(EXTRA_MEASUREMENT_ID)
        val loaded = try {
            if (id != null) app.history.load(id) else app.history.latest()
        } catch (exc: Exception) {
            app.diagnostics.report(
                DiagnosticsCategory.HISTORICO_ERROR,
                "feature.history",
                "Falha ao abrir medição: ${exc.message}",
                exc,
            )
            screen.setStatus("Não foi possível abrir a medição: ${exc.message}")
            null
        }
        measurement = loaded
        if (loaded == null) {
            originView.text = "Nenhuma medição disponível. Faça uma varredura primeiro."
            metaView.text = ""
            analysisView.text = ""
            pointsContainer.removeAllViews()
            return
        }
        originView.text = if (loaded.simulated) {
            "ORIGEM: SIMULAÇÃO. Estes dados NÃO foram medidos no equipamento físico."
        } else {
            "ORIGEM: equipamento físico (USB)."
        }
        metaView.text = buildString {
            append("Data: ${ReportFormat.isoUtc(loaded.timestampEpochMs)}.\n")
            append("Equipamento: ${loaded.device.model}.\n")
            append("Faixa: ${Formatting.mhz(loaded.request.startHz)} a ${Formatting.mhz(loaded.request.endHz)} MHz, ")
            append("passo ${Formatting.khz(loaded.request.stepHz)} kHz, ${loaded.points.size} pontos.\n")
            if (loaded.notes.isNotBlank()) append("Observações: ${loaded.notes}.\n")
            append("Status: ${if (loaded.completed) "completa" else "incompleta"}.")
        }
        renderAnalysis()
        renderPoints(loaded)
    }

    private fun renderAnalysis() {
        val loaded = measurement ?: return
        if (loaded.points.isEmpty()) {
            analysisView.text = "A medição não tem pontos."
            return
        }
        val limit = try {
            parseDecimal(limitEdit.text.toString(), "limite de ROE")
        } catch (exc: Exception) {
            analysisView.text = "Limite inválido: ${exc.message}"
            return
        }
        try {
            val result = Analyzer.analyze(loaded.points, limit)
            analysisView.text = buildString {
                append(result.message).append("\n")
                result.returnLossAtResonanceDb?.let {
                    append("Perda de retorno na ressonância [calculado]: ${Formatting.db(it)}.\n")
                }
                append("Reatância: apenas módulo, sem sinal (o MINI60S não informa se é capacitiva ou indutiva).\n")
                append("Não disponível neste equipamento: S11 complexo, fase, S21, calibração pelo aplicativo, bateria.")
            }
        } catch (exc: Exception) {
            antennaApp().diagnostics.report(
                DiagnosticsCategory.CALCULATION_ERROR,
                "core.domain",
                "Falha na análise: ${exc.message}",
                exc,
            )
            analysisView.text = "Falha na análise: ${exc.message}"
        }
    }

    private fun renderPoints(loaded: Measurement) {
        pointsContainer.removeAllViews()
        val maxShown = 1500
        val shown = loaded.points.take(maxShown)
        for (point in shown) {
            val row = TextView(this).apply {
                text = Formatting.pointRow(point)
                isFocusable = true
                isFocusableInTouchMode = true
                textSize = 16f
                minHeight = dp(this@ResultsActivity, 48)
                setPadding(0, dp(this@ResultsActivity, 4), 0, dp(this@ResultsActivity, 4))
            }
            pointsContainer.addView(row)
        }
        if (loaded.points.size > maxShown) {
            val note = TextView(this).apply {
                text = "Mostrando os primeiros $maxShown de ${loaded.points.size} pontos. " +
                    "Exporte o CSV ou TXT para consultar todos."
                isFocusable = true
                setPadding(0, dp(this@ResultsActivity, 8), 0, 0)
            }
            pointsContainer.addView(note)
        }
        if (loaded.points.isNotEmpty()) {
            val best = loaded.points.minByOrNull { it.swr }
            if (best != null) {
                screen.setStatus(
                    "Menor ROE: ${Formatting.swr(best.swr)} em ${Formatting.mhz(best.frequencyHz)} MHz. " +
                        "Perda de retorno [calculado]: ${Formatting.db(RfMath.returnLossDb(best.swr).takeIf { it.isFinite() })}.",
                )
            }
        }
    }

    private fun startExport(type: String) {
        val loaded = measurement
        if (loaded == null) {
            screen.setStatus("Nenhuma medição para exportar.")
            return
        }
        pendingExport = type
        val base = "antennalab_${loaded.id}"
        when (type) {
            "csv" -> {
                pendingContent = MeasurementCodec.toCsv(loaded)
                createCsv.launch("$base.csv")
            }
            "txt" -> {
                pendingContent = MeasurementCodec.toTxt(loaded)
                createTxt.launch("$base.txt")
            }
            "json" -> {
                pendingContent = MeasurementCodec.toJson(loaded)
                createJson.launch("$base.json")
            }
        }
    }

    private fun writeExport(uri: Uri?) {
        if (uri == null) {
            screen.setStatus("Exportação cancelada.")
            return
        }
        try {
            contentResolver.openOutputStream(uri)?.use { output ->
                output.write(pendingContent.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Não foi possível abrir o arquivo de destino.")
            screen.setStatus("Arquivo exportado com sucesso.")
            antennaApp().diagnostics.event("export_done", "data.export", "Exportação ${pendingExport} concluída.")
        } catch (exc: Exception) {
            antennaApp().diagnostics.report(
                DiagnosticsCategory.EXPORT_ERROR,
                "data.export",
                "Falha na exportação: ${exc.message}",
                exc,
            )
            screen.setStatus("Falha ao exportar: ${exc.message}")
        }
    }

    companion object {
        const val EXTRA_MEASUREMENT_ID = "measurement_id"
    }
}
