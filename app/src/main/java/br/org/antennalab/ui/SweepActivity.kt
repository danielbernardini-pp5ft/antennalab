package br.org.antennalab.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.domain.Formatting
import br.org.antennalab.domain.SweepPoint
import br.org.antennalab.domain.SweepRequest
import br.org.antennalab.domain.ESTIMATED_SECONDS_PER_POINT
import br.org.antennalab.LabController

class SweepActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var startEdit: EditText
    private lateinit var endEdit: EditText
    private lateinit var stepEdit: EditText
    private lateinit var previewView: TextView
    private lateinit var simulationNote: TextView
    private lateinit var startButton: Button
    private lateinit var cancelButton: Button
    private lateinit var resultsButton: Button
    private var lastMeasurementId: String? = null
    private var running = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Varredura")
        simulationNote = screen.addText("", focusable = true)
        screen.addText(
            "O MINI60S mede por faixa e passo: frequência inicial, frequência final e passo em kHz. " +
                "O protocolo não tem quantidade de pontos; o aplicativo calcula os pontos. " +
                "A frequência final não é incluída pelo aparelho (limite exclusivo).",
        )
        screen.addHeading("Parâmetros")
        startEdit = screen.addInput("Frequência inicial em MHz", "7.0", "Exemplo: 7.0")
        endEdit = screen.addInput("Frequência final em MHz", "7.3", "Exemplo: 7.3")
        stepEdit = screen.addInput("Passo em kHz", "25", "Exemplo: 25")
        screen.addButton("Calcular estimativa") { updatePreview() }
        previewView = screen.addText(
            "Informe os parâmetros e toque em Calcular estimativa.",
            focusable = true,
            liveRegion = true,
        )
        screen.addButton("Iniciar varredura") { startSweep() }.also { startButton = it }
        screen.addButton("Interromper varredura") { cancelSweep() }.also { cancelButton = it }
        resultsButton = screen.addButton("Abrir resultados da última varredura") {
            openResults(lastMeasurementId)
        }
        resultsButton.isEnabled = false
        screen.attach()
    }

    override fun onResume() {
        super.onResume()
        updateSimulationNote()
        val latest = antennaApp().controller.latestMeasurement()
        if (latest != null) {
            lastMeasurementId = latest.id
            resultsButton.isEnabled = !running
        }
        updateButtons()
    }

    private fun updateSimulationNote() {
        val controller = antennaApp().controller
        simulationNote.text = when {
            controller.isConnected && controller.isSimulated ->
                "MODO SIMULAÇÃO ATIVO: os dados desta varredura NÃO vêm do equipamento físico."
            controller.isConnected ->
                "Equipamento conectado por USB: ${controller.info?.model ?: "MINI60S/SARK100"}."
            else ->
                "Nenhum equipamento conectado. Abra Conexão para conectar o MINI60S ou ativar o simulador."
        }
    }

    private fun parseRequest(): SweepRequest {
        val startHz = parseMhzToHz(startEdit.text.toString(), "frequência inicial")
        val endHz = parseMhzToHz(endEdit.text.toString(), "frequência final")
        val stepHz = parseKhzToHz(stepEdit.text.toString(), "passo")
        val request = SweepRequest(startHz, endHz, stepHz)
        val caps = antennaApp().controller.analyzer?.capabilities
        request.validate(
            caps?.minFrequencyHz ?: 1_000_000L,
            caps?.maxFrequencyHz ?: 60_000_000L,
        )
        require(request.expectedPoints() <= (caps?.maxReasonablePoints ?: 4000)) {
            "Faixa e passo geram ${request.expectedPoints()} pontos. " +
                "Use um passo maior para ficar dentro de ${caps?.maxReasonablePoints ?: 4000} pontos."
        }
        return request
    }

    private fun updatePreview() {
        try {
            val request = parseRequest()
            val points = request.expectedPoints()
            val seconds = points * ESTIMATED_SECONDS_PER_POINT
            previewView.text = buildString {
                append("Estimativa: $points pontos, de ${Formatting.mhz(request.startHz)} MHz ")
                append("até ${Formatting.mhz(request.endHz)} MHz com passo de ${Formatting.khz(request.stepHz)} kHz. ")
                append("Tempo estimado: ${formatDuration(seconds)} (cerca de ${String.format(java.util.Locale.US, "%.2f", ESTIMATED_SECONDS_PER_POINT)} s por ponto). ")
                append("A varredura é lenta; a interrupção depende do aparelho terminar ou do botão UP no aparelho.")
            }
        } catch (exc: Exception) {
            previewView.text = "Parâmetros inválidos: ${exc.message}"
        }
    }

    private fun startSweep() {
        if (running) return
        val request = try {
            parseRequest()
        } catch (exc: Exception) {
            val message = "Parâmetros inválidos: ${exc.message}"
            previewView.text = message
            previewView.announceForAccessibility(message)
            return
        }
        val controller = antennaApp().controller
        if (!controller.isConnected) {
            val message = "Nenhum equipamento conectado. Conecte o MINI60S ou use o simulador."
            screen.setStatus(message)
            return
        }
        running = true
        updateButtons()
        lastMeasurementId = null
        val points = request.expectedPoints()
        previewView.text = "Varredura em andamento: 0 de $points pontos."
        controller.startSweep(request, object : LabController.SweepCallback {
            override fun onStarted(expectedPoints: Int) {
                screen.setStatus("Varredura iniciada. $expectedPoints pontos previstos.")
            }

            override fun onProgress(point: SweepPoint, count: Int, expected: Int) {
                if (isFinishing || isDestroyed) return
                previewView.text = "Ponto $count de $expected. " + Formatting.pointRow(point)
            }

            override fun onFinished(
                result: br.org.antennalab.device.api.SweepResult?,
                measurementId: String?,
                error: String?,
            ) {
                running = false
                updateButtons()
                if (isFinishing || isDestroyed) return
                if (error != null || result == null) {
                    previewView.text = "Varredura não concluída: ${error ?: "erro desconhecido"}"
                    screen.setStatus("Varredura não concluída. ${error ?: ""}")
                    return
                }
                lastMeasurementId = measurementId
                resultsButton.isEnabled = true
                val label = if (result.simulated) "SIMULAÇÃO concluída" else "Varredura concluída"
                screen.setStatus("$label com ${result.points.size} pontos. Medição salva no histórico.")
                previewView.text = "$label com ${result.points.size} pontos. " +
                    "Primeiro ponto: ${Formatting.pointRow(result.points.first())} " +
                    "Último ponto: ${Formatting.pointRow(result.points.last())}"
            }
        })
    }

    private fun cancelSweep() {
        if (!running) {
            screen.setStatus("Nenhuma varredura em andamento.")
            return
        }
        antennaApp().controller.cancelSweep()
        screen.setStatus(
            "Interrupção solicitada. O aplicativo para de receber os pontos; o aparelho pode " +
                "continuar a varredura até o fim ou até o botão UP ser pressionado.",
        )
    }

    private fun updateButtons() {
        startButton.isEnabled = !running
        cancelButton.isEnabled = running
        resultsButton.isEnabled = !running && lastMeasurementId != null
    }

    private fun openResults(id: String?) {
        val intent = Intent(this, ResultsActivity::class.java)
        if (id != null) intent.putExtra(ResultsActivity.EXTRA_MEASUREMENT_ID, id)
        startActivity(intent)
    }

    private fun formatDuration(seconds: Double): String {
        val total = Math.ceil(seconds).toLong()
        return if (total < 60) "$total s"
        else "${total / 60} min ${total % 60} s"
    }
}
