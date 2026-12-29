package br.org.antennalab.ui

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.assistant.CalibrationAssistant
import br.org.antennalab.assistant.CalibrationStep
import br.org.antennalab.assistant.LoadCheckResult
import br.org.antennalab.domain.Formatting

/**
 * Assistente de calibração do MINI60S.
 *
 * O protocolo PC Link não tem comando de calibração: a calibração é feita no menu
 * do próprio aparelho com cargas de referência. Este assistente guia o procedimento
 * manual, explica as cargas e oferece uma conferência aproximada com carga de 50 Ω.
 */
class CalibrationAssistantActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private var step = CalibrationStep.QUANDO_CALIBRAR
    private var showLoadHelp = false
    private var showMenuHelp = false
    private var showErrorHelp = false
    private var lastCheck: LoadCheckResult? = null
    private var lastCheckText: String = ""
    private var measureResultView: TextView? = null

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        screen = ScreenBuilder(this, "Assistente de calibração")
        screen.addText(
            "Lembrete: o AntennaLab NÃO calibra o MINI60S pelo aplicativo. " +
                "A calibração é feita no menu do próprio aparelho e fica guardada nele.",
            focusable = true,
        )
        screen.addText("Passo ${step.number} de ${CalibrationStep.TOTAL}.")
        when (step) {
            CalibrationStep.QUANDO_CALIBRAR -> renderWhen()
            CalibrationStep.CARGAS -> renderLoads()
            CalibrationStep.ENTRAR_NO_MENU -> renderMenu()
            CalibrationStep.FAZER_PASSOS -> renderSteps()
            CalibrationStep.SAIR_E_CONFERIR -> renderExit()
            CalibrationStep.CONFERENCIA -> renderCheck()
            CalibrationStep.CONCLUIDO -> renderFinished()
        }
        screen.attach()
    }

    private fun renderWhen() {
        screen.addHeading(CalibrationAssistant.title(step))
        screen.addText(
            "Calibre o MINI60S quando:\n" +
                "• for a primeira vez que você usa o aparelho;\n" +
                "• as leituras parecerem erradas (por exemplo, ROE alto em uma carga de 50 Ω);\n" +
                "• o firmware do aparelho for atualizado;\n" +
                "• a temperatura ambiente mudar muito.\n\n" +
                "A calibração usa cargas de referência (resistores de valor conhecido) ligados na saída " +
                "de antena. Leva poucos minutos.",
            focusable = true,
            liveRegion = true,
        )
        screen.addButton("Entendi — ver as cargas necessárias") {
            step = CalibrationStep.CARGAS
            render()
        }
    }

    private fun renderLoads() {
        screen.addHeading(CalibrationAssistant.title(step))
        screen.addText(
            "Você vai precisar de cargas de valor conhecido:\n" +
                "• 50 Ω\n" +
                "• 150 Ω\n" +
                "• 274 Ω (alguns aparelhos mostram 275 Ω no LCD)\n\n" +
                "Use cargas de calibração específicas ou resistores não indutivos. O LCD do MINI60S " +
                "mostra qual carga usar em cada passo — siga sempre o LCD do seu aparelho, mesmo que ele " +
                "peça outra carga ou aberto/sem carga.",
            focusable = true,
            liveRegion = true,
        )
        if (showLoadHelp) {
            screen.addText(
                "Uma carga de calibração é um conector com um resistor de valor conhecido ligado entre o " +
                    "centro e a malha do conector de antena. Não use antena, cabo comprido nem resistor comum " +
                    "de fio enrolado: eles podem ter indutância e dar leitura errada.",
                focusable = true,
                liveRegion = true,
            )
        }
        screen.addButton("Já tenho as cargas separadas — continuar") {
            showLoadHelp = false
            step = CalibrationStep.ENTRAR_NO_MENU
            render()
        }
        screen.addButton(
            if (showLoadHelp) "Ocultar ajuda das cargas" else "O que é uma carga de calibração?",
        ) {
            showLoadHelp = !showLoadHelp
            render()
        }
        screen.addButton("Voltar ao passo anterior") {
            step = CalibrationStep.QUANDO_CALIBRAR
            render()
        }
    }

    private fun renderMenu() {
        screen.addHeading(CalibrationAssistant.title(step))
        screen.addText(
            "No MINI60S:\n" +
                "1. Pressione o botão SET repetidamente até o LCD mostrar CALIBRATION " +
                "(em algumas versões aparece CAL ou Calibrate).\n" +
                "2. Pressione DOWN para entrar.\n\n" +
                "O LCD vai mostrar qual é a primeira carga. Neste momento o aplicativo não está " +
                "controlando o aparelho.",
            focusable = true,
            liveRegion = true,
        )
        if (showMenuHelp) {
            screen.addText(
                "Se não encontrar: pressione SET devagar, um toque por vez. Para escolher uma opção use " +
                    "DOWN; para sair use UP. Se o seu MINI60S não tiver o menu de calibração, pare e " +
                    "consulte o manual do aparelho.",
                focusable = true,
                liveRegion = true,
            )
        }
        screen.addButton("O LCD está pedindo uma carga — continuar") {
            showMenuHelp = false
            step = CalibrationStep.FAZER_PASSOS
            render()
        }
        screen.addButton(
            if (showMenuHelp) "Ocultar ajuda do menu" else "Não encontro CALIBRATION no menu — ver ajuda",
        ) {
            showMenuHelp = !showMenuHelp
            render()
        }
        screen.addButton("Voltar ao passo anterior") {
            step = CalibrationStep.CARGAS
            render()
        }
    }

    private fun renderSteps() {
        screen.addHeading(CalibrationAssistant.title(step))
        screen.addText(
            "Para cada pedido do LCD:\n" +
                "1. Conecte na saída de antena a carga indicada no LCD.\n" +
                "2. Pressione DOWN para confirmar.\n" +
                "3. Aguarde o LCD pedir a próxima carga.\n" +
                "4. Repita até o LCD mostrar Done, OK ou a mensagem de fim.\n\n" +
                "Não desconecte o cabo nem mude o modo PC Link durante a calibração. " +
                "O aplicativo não envia comandos nesta etapa.",
            focusable = true,
            liveRegion = true,
        )
        if (showErrorHelp) {
            screen.addText(
                "Se aparecer erro: confira se a carga é a indicada no LCD, limpe os contatos do conector e " +
                    "tente de novo. Se o erro continuar, desligue e ligue o MINI60S e recomece do passo 3. " +
                    "Se ainda falhar, registre um relatório de diagnóstico e envie para análise.",
                focusable = true,
                liveRegion = true,
            )
        }
        screen.addButton("Terminei as cargas e o LCD indicou o fim — continuar") {
            showErrorHelp = false
            step = CalibrationStep.SAIR_E_CONFERIR
            render()
        }
        screen.addButton(
            if (showErrorHelp) "Ocultar ajuda de erro" else "Apareceu erro no LCD — ver o que fazer",
        ) {
            showErrorHelp = !showErrorHelp
            render()
        }
        screen.addButton("Voltar ao passo anterior") {
            step = CalibrationStep.ENTRAR_NO_MENU
            render()
        }
    }

    private fun renderExit() {
        screen.addHeading(CalibrationAssistant.title(step))
        screen.addText(
            "1. Pressione UP se o aparelho pedir para sair do menu.\n" +
                "2. Desconecte a carga de calibração.\n" +
                "3. Conecte uma carga de 50 Ω (ou a antena que você vai medir).\n" +
                "4. Para usar o aplicativo, coloque o MINI60S de novo no modo PC Link: " +
                "SET até PC Link, DOWN, até o LCD mostrar Waiting Link.\n" +
                "5. Conecte o cabo ao celular ou tablet e permita o acesso USB. " +
                "Use o assistente de conexão se precisar.",
            focusable = true,
            liveRegion = true,
        )
        screen.addButton("Vou verificar com carga de 50 Ω no app") {
            step = CalibrationStep.CONFERENCIA
            render()
        }
        screen.addButton("Concluir por aqui") {
            step = CalibrationStep.CONCLUIDO
            render()
        }
        screen.addButton("Abrir assistente de conexão") {
            startActivity(Intent(this, ConnectionAssistantActivity::class.java))
        }
        screen.addButton("Voltar ao passo anterior") {
            step = CalibrationStep.FAZER_PASSOS
            render()
        }
    }

    private fun renderCheck() {
        screen.addHeading(CalibrationAssistant.title(step))
        screen.addText(
            "Com a carga de 50 Ω conectada na saída de antena e o MINI60S em PC Link, faça uma " +
                "medição no aplicativo. Uma carga de 50 Ω em bom estado deve dar ROE perto de 1.0 e " +
                "resistência perto de 50 Ω. Esta conferência é aproximada e não substitui o procedimento " +
                "do fabricante.",
            focusable = true,
            liveRegion = true,
        )
        val controller = antennaApp().controller
        if (!controller.isConnected || controller.info == null) {
            screen.addText(
                "Nenhum equipamento conectado. Para medir, conecte o MINI60S no modo PC Link e use o " +
                    "assistente de conexão.",
                focusable = true,
                liveRegion = true,
            )
            screen.addButton("Abrir assistente de conexão") {
                startActivity(Intent(this, ConnectionAssistantActivity::class.java))
            }
            screen.addButton("Concluir sem verificar") {
                step = CalibrationStep.CONCLUIDO
                render()
            }
            screen.addButton("Voltar ao passo anterior") {
                step = CalibrationStep.SAIR_E_CONFERIR
                render()
            }
            return
        }
        if (controller.isSimulated) {
            screen.addText(
                "MODO SIMULAÇÃO: a medição abaixo é simulada e não vale para o aparelho físico.",
                focusable = true,
                liveRegion = true,
            )
        }
        val freqEdit = screen.addInput("Frequência para conferir em MHz", "7.1", "Exemplo: 7.1")
        screen.addButton("Medir carga de 50 Ω agora") { measure50Ohm(freqEdit) }
        val resultView = screen.addText(
            lastCheckText.ifBlank { "Toque em Medir carga de 50 Ω agora para ver o resultado." },
            focusable = true,
            liveRegion = true,
        )
        measureResultView = resultView
        screen.addButton("Registrar resultado no diagnóstico") { saveCheckReport() }
        screen.addButton("Concluir") {
            step = CalibrationStep.CONCLUIDO
            render()
        }
        screen.addButton("Voltar ao passo anterior") {
            step = CalibrationStep.SAIR_E_CONFERIR
            render()
        }
    }

    private fun renderFinished() {
        screen.addHeading(CalibrationAssistant.title(step))
        screen.addText(
            "A calibração fica guardada no MINI60S. O AntennaLab não altera a calibração do aparelho.\n\n" +
                "Para medir com o aplicativo, mantenha o MINI60S no modo PC Link e conectado por USB. " +
                "Se a conferência com carga de 50 Ω ficou fora do esperado, repita o procedimento com as " +
                "cargas corretas ou registre um relatório de diagnóstico.",
            focusable = true,
            liveRegion = true,
        )
        screen.addButton("Abrir assistente de conexão") {
            startActivity(Intent(this, ConnectionAssistantActivity::class.java))
        }
        screen.addButton("Abrir Varredura") { startActivity(Intent(this, SweepActivity::class.java)) }
        screen.addButton("Abrir Diagnóstico") { startActivity(Intent(this, DiagnosticsActivity::class.java)) }
        screen.addButton("Voltar ao início") { finish() }
    }

    private fun measure50Ohm(freqEdit: android.widget.EditText) {
        val hz = try {
            parseMhzToHz(freqEdit.text.toString(), "frequência")
        } catch (exc: Exception) {
            screen.setStatus("Valor inválido: ${exc.message}")
            return
        }
        if (hz < 1_000_000L || hz > 60_000_000L) {
            screen.setStatus("A frequência deve ficar entre 1 e 60 MHz.")
            return
        }
        screen.setStatus("Medindo em ${Formatting.mhz(hz)} MHz…")
        val app = antennaApp()
        app.controller.measureAt(hz) { point, error ->
            if (isFinishing || isDestroyed) return@measureAt
            if (error != null || point == null) {
                lastCheck = null
                val message = "Não foi possível medir: ${error ?: "erro desconhecido"}"
                lastCheckText = message
                if (step == CalibrationStep.CONFERENCIA) {
                    measureResultView?.text = message
                    screen.setStatus(message)
                }
                return@measureAt
            }
            val check = CalibrationAssistant.evaluate50OhmLoad(point)
            lastCheck = check
            lastCheckText = buildString {
                if (app.controller.isSimulated) {
                    append("MODO SIMULAÇÃO — resultado simulado, não é do aparelho físico.\n")
                }
                append(CalibrationAssistant.describe(point)).append("\n")
                append(check.verdict)
            }
            if (step == CalibrationStep.CONFERENCIA) {
                measureResultView?.text = lastCheckText
                screen.setStatus(
                    if (check.withinExpectedRange) {
                        "Carga de 50 Ω dentro do esperado."
                    } else {
                        "Carga de 50 Ω fora do esperado. Leia o resultado."
                    },
                )
            }
        }
    }

    private fun saveCheckReport() {
        val check = lastCheck
        if (check == null) {
            screen.setStatus("Faça uma medição com a carga de 50 Ω antes de registrar o resultado.")
            return
        }
        val app = antennaApp()
        val description = buildString {
            append("Assistente de calibração, conferência com carga de 50 Ω: ")
            append(CalibrationAssistant.describe(check.point))
            append(" ")
            append(check.verdict)
        }
        val report = app.diagnostics.createReport(
            category = "manual_report",
            module = "ui.calibration_assistant",
            description = description,
            simulatedFlag = app.controller.isSimulated,
        )
        screen.setStatus(
            "Relatório ${report.id.take(8)} guardado no diagnóstico. Abra Diagnóstico para ver e enviar.",
        )
    }
}
