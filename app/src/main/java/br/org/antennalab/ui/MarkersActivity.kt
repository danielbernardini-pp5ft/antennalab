package br.org.antennalab.ui

import android.os.Bundle
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.domain.Analyzer
import br.org.antennalab.domain.Formatting
import br.org.antennalab.domain.Marker
import br.org.antennalab.domain.Measurement
import br.org.antennalab.domain.RfMath
import br.org.antennalab.domain.SweepPoint

class MarkersActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var freqEdit: EditText
    private lateinit var summaryView: TextView
    private lateinit var listContainer: LinearLayout
    private var measurement: Measurement? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Marcadores")
        screen.addText(
            "O marcador fica no ponto medido mais próximo da frequência informada. " +
                "A precisão depende do passo da varredura.",
        )
        summaryView = screen.addText("", focusable = true)
        freqEdit = screen.addInput("Frequência do marcador em MHz", "", "Exemplo: 7.1")
        screen.addButton("Adicionar marcador na frequência mais próxima") { addMarkerAtFrequency() }
        screen.addButton("Adicionar marcador na ressonância (menor ROE)") { addMarkerAtResonance() }
        screen.addButton("Ir para a ressonância") { showResonance() }
        screen.addHeading("Marcadores da medição")
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        screen.addView(listContainer)
        screen.attach()
    }

    override fun onResume() {
        super.onResume()
        loadMeasurement()
        render()
    }

    private fun loadMeasurement() {
        val app = antennaApp()
        val id = intent.getStringExtra(ResultsActivity.EXTRA_MEASUREMENT_ID)
        measurement = try {
            if (id != null) app.history.load(id) else app.history.latest()
        } catch (_: Exception) {
            null
        }
    }

    private fun render() {
        val loaded = measurement
        listContainer.removeAllViews()
        if (loaded == null) {
            summaryView.text = "Nenhuma medição disponível. Faça uma varredura primeiro."
            return
        }
        summaryView.text = buildString {
            append("Medição ${loaded.id}: ${loaded.points.size} pontos, ")
            append("${Formatting.mhz(loaded.request.startHz)} a ${Formatting.mhz(loaded.request.endHz)} MHz")
            if (loaded.simulated) append(" — SIMULAÇÃO")
            append(".")
        }
        if (loaded.markers.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Nenhum marcador nesta medição."
                isFocusable = true
            }
            listContainer.addView(empty)
        }
        for (marker in loaded.markers) {
            val point = Analyzer.nearestPoint(loaded.points, marker.frequencyHz)
            val detail = TextView(this).apply {
                text = markerText(loaded, marker, point)
                isFocusable = true
                isFocusableInTouchMode = true
                textSize = 16f
                minHeight = dp(this@MarkersActivity, 48)
                setPadding(0, dp(this@MarkersActivity, 6), 0, dp(this@MarkersActivity, 2))
            }
            listContainer.addView(detail)
            val delete = android.widget.Button(this).apply {
                text = "Excluir ${marker.name}"
                isAllCaps = false
                minHeight = dp(this@MarkersActivity, 48)
                setOnClickListener { deleteMarker(marker) }
            }
            listContainer.addView(delete)
        }
    }

    private fun markerText(loaded: Measurement, marker: Marker, point: SweepPoint?): String = buildString {
        append("${marker.name}, frequência ${Formatting.mhz(marker.frequencyHz)} MHz. ")
        if (point != null) {
            append("ROE ${Formatting.swr(point.swr)}. ")
            append("Resistência ${Formatting.ohms(point.resistanceOhm)}. ")
            append("Reatância módulo ${Formatting.ohms(point.reactanceMagnitudeOhm)}. ")
            append("Impedância módulo ${Formatting.ohms(point.impedanceMagnitudeOhm)}. ")
            val rl = RfMath.returnLossDb(point.swr)
            append("Perda de retorno calculada ${Formatting.db(rl.takeIf { it.isFinite() })}. ")
            val diff = marker.frequencyHz - point.frequencyHz
            if (diff != 0L) append("Ponto medido mais próximo fica a ${diff} Hz do marcador.")
        } else {
            append("Sem ponto medido correspondente.")
        }
    }

    private fun addMarkerAtFrequency() {
        val loaded = measurement ?: return
        val hz = try {
            parseMhzToHz(freqEdit.text.toString(), "frequência do marcador")
        } catch (exc: Exception) {
            screen.setStatus("Frequência inválida: ${exc.message}")
            return
        }
        val point = Analyzer.nearestPoint(loaded.points, hz)
        if (point == null) {
            screen.setStatus("A medição não tem pontos.")
            return
        }
        addMarkerAt(loaded, point)
    }

    private fun addMarkerAtResonance() {
        val loaded = measurement ?: return
        if (loaded.points.isEmpty()) {
            screen.setStatus("A medição não tem pontos.")
            return
        }
        addMarkerAt(loaded, loaded.points.minByOrNull { it.swr }!!)
    }

    private fun addMarkerAt(loaded: Measurement, point: SweepPoint) {
        val nextNumber = loaded.markers.size + 1
        val marker = Marker(
            id = "mk_${System.currentTimeMillis()}",
            name = "M$nextNumber",
            frequencyHz = point.frequencyHz,
            note = "",
        )
        val updated = loaded.copy(markers = loaded.markers + marker)
        try {
            antennaApp().history.save(updated)
            measurement = updated
            screen.setStatus("Marcador ${marker.name} criado. " + markerText(updated, marker, point))
            antennaApp().diagnostics.event("marker_added", "application.markers", "Marcador ${marker.name} em ${point.frequencyHz} Hz.")
            render()
        } catch (exc: Exception) {
            screen.setStatus("Não foi possível salvar o marcador: ${exc.message}")
        }
    }

    private fun deleteMarker(marker: Marker) {
        val loaded = measurement ?: return
        val updated = loaded.copy(markers = loaded.markers.filterNot { it.id == marker.id })
        try {
            antennaApp().history.save(updated)
            measurement = updated
            screen.setStatus("Marcador ${marker.name} excluído.")
            render()
        } catch (exc: Exception) {
            screen.setStatus("Não foi possível excluir o marcador: ${exc.message}")
        }
    }

    private fun showResonance() {
        val loaded = measurement ?: return
        if (loaded.points.isEmpty()) {
            screen.setStatus("A medição não tem pontos.")
            return
        }
        try {
            val analysis = Analyzer.analyze(loaded.points)
            val index = analysis.resonanceIndex ?: return
            val point = loaded.points[index]
            screen.setStatus("Ressonância: " + Formatting.pointRow(point) + ". " + analysis.message)
        } catch (exc: Exception) {
            screen.setStatus("Não foi possível analisar: ${exc.message}")
        }
    }
}
