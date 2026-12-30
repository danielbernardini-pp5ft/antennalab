package br.org.antennalab.diagnostics

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Categorias de erro e eventos usados em relatórios e telas. */
object DiagnosticsCategory {
    const val APP_START = "app_start"
    const val CRASH = "crash"
    const val USB_CONNECT = "usb_connect"
    const val USB_PERMISSION = "usb_permission"
    const val USB_OPEN = "usb_open"
    const val BLUETOOTH_CONNECT = "bluetooth_connect"
    const val BLUETOOTH_PERMISSION = "bluetooth_permission"
    const val DEVICE_NOT_RECOGNIZED = "device_not_recognized"
    const val SERIAL_ERROR = "serial_error"
    const val PROTOCOL_TIMEOUT = "protocol_timeout"
    const val PROTOCOL_RESPONSE = "protocol_response"
    const val SCAN_ERROR = "scan_error"
    const val CALCULATION_ERROR = "calculation_error"
    const val UPDATE_ERROR = "update_error"
    const val EXPORT_ERROR = "export_error"
    const val DIAGNOSTICS_UPLOAD = "diagnostics_upload"
    const val HISTORICO_ERROR = "history_error"

    /** Classifica uma falha de conexão pela mensagem, sem depender do tipo de exceção. */
    fun classifyConnectError(message: String): String {
        val text = message.lowercase()
        return when {
            text.contains("permiss") && text.contains("negad") && text.contains("bluetooth") -> BLUETOOTH_PERMISSION
            text.contains("lacks permission") && text.contains("bluetooth") -> BLUETOOTH_PERMISSION
            text.contains("bloqueou") && text.contains("bluetooth") -> BLUETOOTH_PERMISSION
            text.contains("permiss") && text.contains("negad") -> USB_PERMISSION
            text.contains("bluetooth") || text.contains("paread") || text.contains("socket") ||
                text.contains("rfcomm") -> BLUETOOTH_CONNECT
            text.contains("tempo esgotado") || text.contains("timeout") -> PROTOCOL_TIMEOUT
            text.contains("resposta inesperada") || text.contains("formato") ||
                text.contains("interpret") -> PROTOCOL_RESPONSE
            text.contains("porta serial") || text.contains("driver serial") ||
                text.contains("serial") -> SERIAL_ERROR
            text.contains("não reconhecido") || text.contains("não respondeu") ||
                text.contains("não identific") || text.contains("não tem driver") -> DEVICE_NOT_RECOGNIZED
            else -> USB_CONNECT
        }
    }

    /** Classifica uma falha de varredura ou medição pontual pela mensagem. */
    fun classifyScanError(message: String, simulated: Boolean = false): String {
        val text = message.lowercase()
        return when {
            text.contains("tempo esgotado") || text.contains("timeout") -> PROTOCOL_TIMEOUT
            text.contains("resposta inesperada") || text.contains("formato") ||
                text.contains("interpret") || text.contains("linha") -> PROTOCOL_RESPONSE
            text.contains("porta serial") || text.contains("desconectad") || text.contains("bluetooth") ||
                text.contains("cabo") || text.contains("escrita") || text.contains("leitura") -> SERIAL_ERROR
            text.contains("não reconhecido") || text.contains("não respondeu") -> DEVICE_NOT_RECOGNIZED
            simulated -> DEVICE_NOT_RECOGNIZED
            else -> SCAN_ERROR
        }
    }
}

/** Um evento registrado antes ou durante um erro. */
data class DiagnosticEvent(
    val timestampMs: Long,
    val type: String,
    val module: String,
    val message: String,
    val detail: Map<String, String> = emptyMap(),
)

/** Troca de comando/resposta com o equipamento. */
data class ProtocolExchange(
    val command: String,
    val response: String,
    val durationMs: Long,
    val note: String = "",
)

data class DiagnosticReport(
    val id: String,
    val createdAtMs: Long,
    val category: String,
    val module: String,
    val description: String,
    val simulated: Boolean,
    val appVersionName: String,
    val appVersionCode: Int,
    val buildDate: String,
    val androidVersion: String,
    val deviceModel: String,
    val usb: Map<String, String>,
    val protocol: List<ProtocolExchange>,
    val steps: List<DiagnosticEvent>,
    val stackTrace: String,
    val fingerprint: String,
    val deviceManufacturer: String = "",
    val androidRelease: String = "",
    val sdkInt: Int = 0,
    val abis: String = "",
    val usbHostSupported: String = "",
)

enum class ReportStatus { PENDING, SENT, FAILED }

data class ReportUploadState(
    val reportId: String,
    val status: ReportStatus = ReportStatus.PENDING,
    val attempts: Int = 0,
    val lastAttemptMs: Long = 0,
    val issueNumber: Int? = null,
    val issueUrl: String = "",
    val lastError: String = "",
)

sealed class UploadOutcome {
    data class Success(val issueNumber: Int?, val issueUrl: String = "") : UploadOutcome()
    data class Retryable(val message: String) : UploadOutcome()
    data class Permanent(val message: String) : UploadOutcome()
}

/** Filtro de privacidade aplicado antes de gravar ou enviar texto livre. */
object PrivacyFilter {
    private val ghToken = Regex("gh[pousr]_[A-Za-z0-9]{20,}")
    private val ghFine = Regex("github_pat_[A-Za-z0-9_]{20,}")
    private val bearer = Regex("(?i)Bearer\\s+[A-Za-z0-9._\\-]+")
    private val genericToken = Regex("(?i)(token|senha|password|secret|chave)\\s*[=:]\\s*\\S+")
    private val email = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val winUserPath = Regex("(?i)[A-Z]:\\\\Users\\\\[^\\\\\\s\"']+")
    private val unixHome = Regex("(?i)/(home|Users)/[^/\\s\"']+")
    private val androidDataPath = Regex("/data/(user|data)/[^/\\s\"']+")
    private val macAddress = Regex("(?i)(?:[0-9a-f]{2}:){5}[0-9a-f]{2}")

    fun sanitize(text: String, maxLength: Int = 8_000): String {
        if (text.isEmpty()) return text
        var value = text
        value = ghToken.replace(value, "<token>")
        value = ghFine.replace(value, "<token>")
        value = bearer.replace(value, "Bearer <token>")
        value = genericToken.replace(value) { "${it.groupValues[1]}=<redacted>" }
        value = email.replace(value, "<email>")
        value = winUserPath.replace(value, "C:\\\\Users\\\\<usuario>")
        value = unixHome.replace(value, "/<home>/<usuario>")
        value = androidDataPath.replace(value, "/data/<app>")
        value = macAddress.replace(value, "<mac>")
        return if (value.length > maxLength) value.take(maxLength) + "…[truncado]" else value
    }

    fun sanitizeMap(map: Map<String, String>, maxLength: Int = 500): Map<String, String> =
        map.mapValues { sanitize(it.value, maxLength) }

    fun sanitizeSteps(steps: List<DiagnosticEvent>, keep: Int = 80): List<DiagnosticEvent> =
        steps.takeLast(keep).map {
            it.copy(
                message = sanitize(it.message, 1_000),
                detail = sanitizeMap(it.detail),
            )
        }
}

/** Identificador determinístico para agrupar relatórios semelhantes no GitHub. */
object Fingerprint {
    fun compute(category: String, module: String, description: String, stackTrace: String): String {
        val normalizedTrace = stackTrace.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("at ") || it.contains("br.org.antennalab") }
            .take(8)
            .joinToString("|")
        val normalizedDescription = description
            .replace(Regex("[0-9]+"), "#")
            .trim()
            .take(200)
        val canonical = "$category|$module|$normalizedDescription|$normalizedTrace"
        return sha256Hex(canonical.toByteArray(Charsets.UTF_8))
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

/** Política de novas tentativas de envio. */
object RetryPolicy {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE

    fun delayMs(attempt: Int): Long {
        if (attempt <= 0) return 0
        val base = MINUTE shl (attempt - 1).coerceIn(0, 10)
        return base.coerceAtMost(12 * HOUR)
    }

    fun shouldRetry(attempts: Int): Boolean = attempts < 12

    fun isDue(state: ReportUploadState, nowMs: Long): Boolean {
        if (state.status == ReportStatus.SENT) return false
        if (state.attempts == 0) return true
        return nowMs - state.lastAttemptMs >= delayMs(state.attempts)
    }
}

object ReportFormat {
    fun isoUtc(timestampMs: Long): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date(timestampMs))
    }

    fun statusText(state: ReportUploadState): String = when (state.status) {
        ReportStatus.PENDING -> "Aguardando envio (tentativas: ${state.attempts})"
        ReportStatus.SENT -> "Enviado" + (state.issueNumber?.let { " — problema número $it no GitHub" } ?: "")
        ReportStatus.FAILED -> "Falha no envio: ${state.lastError.ifBlank { "erro desconhecido" }}"
    }

    /** Texto completo do relatório para visualização antes do envio e para o TalkBack. */
    fun preview(report: DiagnosticReport, state: ReportUploadState? = null): String = buildString {
        append("Relatório ${report.id}.\n")
        append("Data: ${isoUtc(report.createdAtMs)}.\n")
        append("Categoria: ${report.category}. Módulo: ${report.module}.\n")
        append("Modo: ${if (report.simulated) "SIMULAÇÃO (sem hardware)" else "equipamento físico"}.\n")
        if (state != null) append("Situação: ${statusText(state)}.\n")
        append("AntennaLab ${report.appVersionName} (código ${report.appVersionCode}), compilado em ${report.buildDate}.\n")
        val device = buildString {
            if (report.deviceManufacturer.isNotBlank()) append("${report.deviceManufacturer} ")
            append(report.deviceModel.ifBlank { "aparelho não informado" })
        }
        append("Aparelho: $device. Android: ${report.androidVersion}.\n")
        if (report.androidRelease.isNotBlank() || report.sdkInt > 0) {
            append("Android ${report.androidRelease} (API ${report.sdkInt}). Arquiteturas: ${report.abis.ifBlank { "não informadas" }}.\n")
        }
        if (report.usbHostSupported.isNotBlank()) {
            append("Suporte a USB Host (OTG): ${report.usbHostSupported}.\n")
        }
        if (report.usb.isNotEmpty()) {
            val label = if (report.usb["transporte"]?.startsWith("Bluetooth") == true) "Bluetooth" else "USB"
            append("$label: ")
            append(report.usb.entries.joinToString("; ") { "${it.key}=${it.value}" })
            append(".\n")
        }
        append("Descrição: ${report.description}\n")
        if (report.fingerprint.isNotBlank()) append("Fingerprint: ${report.fingerprint}.\n")
        if (report.steps.isNotEmpty()) {
            append("\nEventos recentes (${report.steps.size}):\n")
            report.steps.takeLast(25).forEach { step ->
                append("- ${isoUtc(step.timestampMs)} [${step.type}] ${step.module}: ${step.message}")
                if (step.detail.isNotEmpty()) {
                    append(" (")
                    append(step.detail.entries.joinToString(", ") { "${it.key}=${it.value}" })
                    append(")")
                }
                append("\n")
            }
        }
        if (report.protocol.isNotEmpty()) {
            append("\nÚltimas trocas de protocolo (${report.protocol.size}):\n")
            report.protocol.takeLast(10).forEach { exchange ->
                append("> ${exchange.command}\n")
                append("< ${exchange.response.replace("\r", "\\r").replace("\n", "\\n")} (${exchange.durationMs} ms")
                if (exchange.note.isNotBlank()) append(", ${exchange.note}")
                append(")\n")
            }
        }
        if (report.stackTrace.isNotBlank()) {
            append("\nPilha de erro:\n${report.stackTrace.take(6_000)}\n")
        }
    }
}
