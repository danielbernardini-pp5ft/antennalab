package br.org.antennalab.diagnostics

import br.org.antennalab.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Envio de relatórios ao serviço de diagnóstico por HTTPS.
 * O aplicativo NÃO contém token do GitHub; o serviço (Cloudflare Worker + GitHub App)
 * recebe o relatório e cria a issue.
 */
class DiagnosticsUploader(
    private val endpoint: String,
    private val appVersionName: String = BuildConfig.VERSION_NAME,
    private val allowInsecureHttp: Boolean = BuildConfig.DEBUG,
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 15_000,
) {
    val isConfigured: Boolean
        get() {
            val url = endpoint.trim()
            if (url.isEmpty()) return false
            return url.startsWith("https://") || (allowInsecureHttp && url.startsWith("http://"))
        }

    fun buildPayload(report: DiagnosticReport, installationId: String): JSONObject {
        val payload = DiagnosticsManager.reportToJson(report)
        payload.put("install_id", installationId)
        payload.put("schema", "antennalab.diagnostic_report")
        payload.put("schema_version", 1)
        return payload
    }

    fun upload(report: DiagnosticReport, installationId: String): UploadOutcome {
        if (!isConfigured) {
            return UploadOutcome.Permanent("Serviço de diagnóstico não configurado neste build.")
        }
        var payload = buildPayload(report, installationId)
        var text = payload.toString()
        if (text.toByteArray(Charsets.UTF_8).size > MAX_PAYLOAD_BYTES) {
            // Reduz o relatório antes de enviar, sem perder a identificação do erro.
            payload = buildPayload(
                report.copy(
                    stackTrace = report.stackTrace.take(2_000),
                    steps = report.steps.takeLast(20),
                    protocol = report.protocol.takeLast(10),
                ),
                installationId,
            )
            text = payload.toString()
        }
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_PAYLOAD_BYTES) {
            return UploadOutcome.Permanent("Relatório excede o limite de ${MAX_PAYLOAD_BYTES / 1024} KB.")
        }
        val url = endpoint.trim()
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.connectTimeout = connectTimeoutMs
                connection.readTimeout = readTimeoutMs
                connection.doOutput = true
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "AntennaLab-Diagnostics/$appVersionName")
                connection.outputStream.use { it.write(bytes) }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                when {
                    code in 200..299 -> {
                        val json = try {
                            JSONObject(body)
                        } catch (_: Exception) {
                            JSONObject()
                        }
                        val issueNumber = if (json.has("issue_number") && !json.isNull("issue_number")) {
                            json.optInt("issue_number").takeIf { it > 0 }
                        } else null
                        UploadOutcome.Success(issueNumber, json.optString("issue_url", ""))
                    }
                    code == 408 || code == 429 || code in 500..599 ->
                        UploadOutcome.Retryable("Servidor respondeu HTTP $code.")
                    code in 400..499 ->
                        UploadOutcome.Permanent("Relatório recusado pelo servidor (HTTP $code): ${body.take(200)}")
                    else -> UploadOutcome.Retryable("Resposta inesperada do servidor: HTTP $code.")
                }
            } finally {
                connection.disconnect()
            }
        } catch (exc: IOException) {
            UploadOutcome.Retryable("Sem conexão com o serviço de diagnóstico: ${exc.message ?: "falha de rede"}")
        } catch (exc: Exception) {
            UploadOutcome.Permanent("Erro ao enviar relatório: ${exc.message ?: "erro desconhecido"}")
        }
    }

    companion object {
        const val MAX_PAYLOAD_BYTES = 64 * 1024
    }
}
