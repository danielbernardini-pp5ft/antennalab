package br.org.antennalab.ui

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.data.MeasurementCodec
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.domain.Analyzer
import br.org.antennalab.domain.Formatting
import br.org.antennalab.domain.Measurement

class HistoryActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var listContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Histórico")
        screen.addText(
            "Cada varredura concluída é salva neste aparelho. Toque em Abrir resultados para consultar, " +
                "marcar ou exportar. Medições de simulação são identificadas.",
        )
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        screen.addView(listContainer)
        screen.attach()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val app = antennaApp()
        listContainer.removeAllViews()
        val items = try {
            app.history.listSummaries()
        } catch (exc: Exception) {
            app.diagnostics.report(
                DiagnosticsCategory.HISTORICO_ERROR,
                "feature.history",
                "Falha ao listar o histórico: ${exc.message}",
                exc,
            )
            screen.setStatus("Falha ao listar o histórico: ${exc.message}")
            return
        }
        if (items.isEmpty()) {
            screen.setStatus("Nenhuma medição salva ainda.")
            return
        }
        screen.setStatus("${items.size} medição(ões) no histórico.")
        for (item in items) {
            listContainer.addView(makeSummary(item))
            listContainer.addView(android.widget.Button(this).apply {
                text = "Abrir resultados de ${formatDateTime(item.timestampEpochMs)}"
                isAllCaps = false
                contentDescription = "Abrir resultados de ${formatDateTime(item.timestampEpochMs)}, ${summaryLine(item)}"
                minHeight = dp(this@HistoryActivity, 48)
                setOnClickListener {
                    startActivity(
                        Intent(this@HistoryActivity, ResultsActivity::class.java)
                            .putExtra(ResultsActivity.EXTRA_MEASUREMENT_ID, item.id),
                    )
                }
            })
            listContainer.addView(android.widget.Button(this).apply {
                text = "Editar observações de ${formatDateTime(item.timestampEpochMs)}"
                isAllCaps = false
                minHeight = dp(this@HistoryActivity, 48)
                setOnClickListener { editNotes(item) }
            })
            listContainer.addView(android.widget.Button(this).apply {
                text = "Excluir medição de ${formatDateTime(item.timestampEpochMs)}"
                isAllCaps = false
                minHeight = dp(this@HistoryActivity, 48)
                setOnClickListener { confirmDelete(item) }
            })
        }
    }

    private fun summaryLine(item: Measurement): String = buildString {
        append("${formatDateTime(item.timestampEpochMs)}. ")
        append(if (item.simulated) "SIMULAÇÃO. " else "Equipamento físico. ")
        append("${Formatting.mhz(item.request.startHz)} a ${Formatting.mhz(item.request.endHz)} MHz, ")
        append("passo ${Formatting.khz(item.request.stepHz)} kHz, ${item.points.size} pontos. ")
        val analysis = try {
            if (item.points.isNotEmpty()) Analyzer.analyze(item.points) else null
        } catch (_: Exception) {
            null
        }
        val resonance = analysis?.resonanceHz
        if (resonance != null) {
            append("Menor ROE ${analysis?.minSwr?.let { Formatting.swr(it) }} em ${Formatting.mhz(resonance)} MHz. ")
        }
        append("Marcadores: ${item.markers.size}. ")
        if (item.notes.isNotBlank()) append("Observações: ${item.notes}.")
    }

    private fun makeSummary(item: Measurement): TextView =
        TextView(this).apply {
            text = summaryLine(item)
            isFocusable = true
            isFocusableInTouchMode = true
            textSize = 16f
            minHeight = dp(this@HistoryActivity, 48)
            setPadding(0, dp(this@HistoryActivity, 10), 0, dp(this@HistoryActivity, 4))
        }

    private fun editNotes(item: Measurement) {
        val edit = EditText(this).apply {
            setText(item.notes)
            hint = "Observações"
            contentDescription = "Observações da medição"
            minHeight = dp(this@HistoryActivity, 48)
        }
        AlertDialog.Builder(this)
            .setTitle("Observações da medição")
            .setView(edit)
            .setPositiveButton("Salvar") { _, _ ->
                try {
                    val updated = item.copy(notes = edit.text.toString().take(500))
                    antennaApp().history.save(updated)
                    screen.setStatus("Observações salvas.")
                    render()
                } catch (exc: Exception) {
                    antennaApp().diagnostics.report(
                        DiagnosticsCategory.HISTORICO_ERROR,
                        "feature.history",
                        "Falha ao salvar observações: ${exc.message}",
                        exc,
                    )
                    screen.setStatus("Falha ao salvar observações: ${exc.message}")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmDelete(item: Measurement) {
        AlertDialog.Builder(this)
            .setTitle("Excluir medição")
            .setMessage("Excluir a medição de ${formatDateTime(item.timestampEpochMs)}? Esta ação não pode ser desfeita.")
            .setPositiveButton("Excluir") { _, _ ->
                try {
                    antennaApp().history.delete(item.id)
                    screen.setStatus("Medição excluída.")
                    render()
                } catch (exc: Exception) {
                    screen.setStatus("Falha ao excluir: ${exc.message}")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
