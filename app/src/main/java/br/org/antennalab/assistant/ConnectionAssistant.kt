package br.org.antennalab.assistant

import br.org.antennalab.diagnostics.DiagnosticsCategory

/**
 * Passos do assistente de conexão com o equipamento.
 * O assistente é um guia: ele não coloca o MINI60S em PC Link sozinho.
 */
enum class ConnectionStep(val number: Int) {
    PREPARAR_APARELHO(1),
    CONECTAR_CABO(2),
    SELECIONAR_DISPOSITIVO(3),
    CONFERIR_CONEXAO(4),
    CONCLUIDO(5);

    companion object {
        val TOTAL: Int get() = values().size
        fun fromNumber(number: Int): ConnectionStep =
            values().firstOrNull { it.number == number } ?: PREPARAR_APARELHO
    }
}

object ConnectionAssistant {

    fun next(step: ConnectionStep): ConnectionStep = when (step) {
        ConnectionStep.PREPARAR_APARELHO -> ConnectionStep.CONECTAR_CABO
        ConnectionStep.CONECTAR_CABO -> ConnectionStep.SELECIONAR_DISPOSITIVO
        ConnectionStep.SELECIONAR_DISPOSITIVO -> ConnectionStep.CONFERIR_CONEXAO
        ConnectionStep.CONFERIR_CONEXAO -> ConnectionStep.CONCLUIDO
        ConnectionStep.CONCLUIDO -> ConnectionStep.CONCLUIDO
    }

    fun previous(step: ConnectionStep): ConnectionStep? = when (step) {
        ConnectionStep.PREPARAR_APARELHO -> null
        ConnectionStep.CONECTAR_CABO -> ConnectionStep.PREPARAR_APARELHO
        ConnectionStep.SELECIONAR_DISPOSITIVO -> ConnectionStep.CONECTAR_CABO
        ConnectionStep.CONFERIR_CONEXAO -> ConnectionStep.SELECIONAR_DISPOSITIVO
        ConnectionStep.CONCLUIDO -> ConnectionStep.CONFERIR_CONEXAO
    }

    fun title(step: ConnectionStep): String = when (step) {
        ConnectionStep.PREPARAR_APARELHO -> "Coloque o MINI60S no modo PC Link"
        ConnectionStep.CONECTAR_CABO -> "Conecte o cabo ao celular ou tablet"
        ConnectionStep.SELECIONAR_DISPOSITIVO -> "Escolha o dispositivo e permita o acesso USB"
        ConnectionStep.CONFERIR_CONEXAO -> "Confira a conexão"
        ConnectionStep.CONCLUIDO -> "Conexão concluída"
    }

    /**
     * Orientação prática para uma falha de conexão, de acordo com a categoria e a mensagem.
     * Nenhuma dica promete o que o aplicativo não pode fazer.
     */
    fun tipFor(category: String, message: String): String {
        val text = message.lowercase()
        return when {
            category == DiagnosticsCategory.BLUETOOTH_PERMISSION ->
                "Permita o acesso a dispositivos próximos (Bluetooth) para o AntennaLab na janela do Android. " +
                    "Se a janela não aparecer, abra Configurações do Android > Aplicativos > AntennaLab > " +
                    "Permissões e permita Dispositivos próximos; depois teste de novo."
            category == DiagnosticsCategory.BLUETOOTH_CONNECT ->
                "O Bluetooth não completou a conexão. Confirme que o analisador está ligado, que o Bluetooth " +
                    "do MINI60S está pareado no Android e que o MINI60S está em PC Link (Waiting Link). " +
                    "Outros dispositivos pareados, como fones, não respondem ao protocolo. Se o Bluetooth não " +
                    "conectar, use o cabo USB com OTG. Se o Android pedir PIN no pareamento, consulte o manual " +
                    "do MINI60S."
            category == DiagnosticsCategory.USB_PERMISSION ||
                (text.contains("permiss") && text.contains("negad")) ->
                "A permissão USB é obrigatória. Toque em Permitir ou OK na janela do Android. " +
                    "Se a janela não aparecer, desconecte o cabo, conecte de novo e toque em Conectar."
            category == DiagnosticsCategory.SERIAL_ERROR ||
                text.contains("driver serial") || text.contains("porta serial") || text.contains("chip") ->
                "O adaptador serial não abriu a porta. Confira se o cabo está bem encaixado, " +
                    "feche outros aplicativos que usem USB e tente de novo. Se o chip do conversor não for " +
                    "reconhecido, use outro adaptador FTDI, CH340, CP210x, PL2303 ou CDC-ACM. " +
                    "Registre o problema para enviar VID, PID e interfaces."
            category == DiagnosticsCategory.PROTOCOL_TIMEOUT ||
                text.contains("tempo esgotado") || text.contains("timeout") ->
                "O equipamento não respondeu. No MINI60S, pressione SET até PC Link e depois DOWN; " +
                    "o LCD deve mostrar Waiting Link. Confirme também que o cabo está bom e que o aparelho " +
                    "está ligado. Tente de novo."
            category == DiagnosticsCategory.PROTOCOL_RESPONSE ||
                text.contains("resposta inesperada") ->
                "O equipamento respondeu com dados estranhos. Desconecte e reconecte o cabo, confirme o " +
                    "modo PC Link (Waiting Link) e tente de novo. Se continuar, registre o problema no diagnóstico."
            category == DiagnosticsCategory.DEVICE_NOT_RECOGNIZED ||
                text.contains("não respondeu") || text.contains("não reconhecido") ||
                text.contains("não tem driver") ->
                "O MINI60S não respondeu ao teste de protocolo. Confirme se o LCD mostra Waiting Link e se " +
                    "o aparelho está em PC Link. Se o modo expirou, coloque de novo em PC Link e tente outra vez."
            category == DiagnosticsCategory.USB_OPEN ->
                "Não foi possível abrir a porta USB. Desconecte e reconecte o cabo, confirme a permissão USB " +
                    "e tente de novo. Se outro aplicativo estiver usando o USB, feche-o."
            else ->
                "Confira o adaptador OTG, o cabo USB, o modo PC Link (Waiting Link) e a permissão USB. " +
                    "Tente de novo; se continuar, registre o problema no diagnóstico e envie o relatório."
        }
    }
}
