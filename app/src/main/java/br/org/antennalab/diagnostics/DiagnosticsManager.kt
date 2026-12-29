package br.org.antennalab.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import br.org.antennalab.BuildConfig
import br.org.antennalab.data.SettingsStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.ArrayDeque
import java.util.UUID

/**
 * Módulo de Diagnóstico do AntennaLab.
 *
 * - Mantém últimos eventos e trocas de protocolo em memória (buffer circular).
 * - Grava eventos em arquivo local (JSONL).
 * - Cria relatórios completos, com identificador único e assinatura (fingerprint).
 * - Guarda relatórios localmente até o envio; nunca descarta relatório pendente.
 * - Envia por HTTPS ao serviço configurado (Cloudflare Worker), sem token no APK.
 */
class DiagnosticsManager(
    context: Context,
    private val settings: SettingsStore,
    private val uploader: DiagnosticsUploader,
) {
    private val appContext: Context = context.applicationContext
    private val eventsDir: File = context.filesDir.resolve("diagnostics/events").apply { mkdirs() }
    private val reportsDir: File = context.filesDir.resolve("diagnostics/reports").apply { mkdirs() }

    private val events = ArrayDeque<DiagnosticEvent>()
    private val protocolExchanges = ArrayDeque<ProtocolExchange>()
    private var currentSessionFile: File = newSessionFile()

    @Volatile
    var usbSnapshot: Map<String, String> = emptyMap()

    @Volatile
    var simulated: Boolean = false

    private fun newSessionFile(): File =
        File(eventsDir, "session-${System.currentTimeMillis()}.jsonl")

    @Synchronized
    fun startSession() {
        currentSessionFile = newSessionFile()
        event(DiagnosticsCategory.APP_START, "app", "Aplicativo iniciado.")
    }

    @Synchronized
    fun event(type: String, module: String, message: String, detail: Map<String, String> = emptyMap()) {
        val cleanMessage = PrivacyFilter.sanitize(message, 1_000)
        val cleanDetail = PrivacyFilter.sanitizeMap(detail)
        val event = DiagnosticEvent(System.currentTimeMillis(), type, module, cleanMessage, cleanDetail)
        events.addLast(event)
        while (events.size > 120) events.removeFirst()
        try {
            val obj = JSONObject()
                .put("ts", event.timestampMs)
                .put("type", event.type)
                .put("module", event.module)
                .put("message", event.message)
                .put("detail", JSONObject(cleanDetail))
            currentSessionFile.appendText(obj.toString() + "\n", Charsets.UTF_8)
        } catch (_: Exception) {
            // Falha ao gravar log não pode derrubar o aplicativo.
        }
    }

    @Synchronized
    fun protocol(command: String, response: String, durationMs: Long, note: String = "") {
        val cleanResponse = PrivacyFilter.sanitize(response, 2_000)
        val exchange = ProtocolExchange(command, cleanResponse, durationMs, note)
        protocolExchanges.addLast(exchange)
        while (protocolExchanges.size > 60) protocolExchanges.removeFirst()
        event(
            "protocol",
            "device.protocol",
            "Comando: $command; resposta: ${cleanResponse.take(200)}",
            mapOf("duration_ms" to durationMs.toString()),
        )
    }

    @Synchronized
    fun recentEvents(count: Int = 20): List<DiagnosticEvent> = events.toList().takeLast(count)

    @Synchronized
    fun recentProtocol(count: Int = 10): List<ProtocolExchange> = protocolExchanges.toList().takeLast(count)

    /**
     * Cria e armazena um relatório. Não envia por conta própria; use [uploadPending].
     */
    @Synchronized
    fun createReport(
        category: String,
        module: String,
        description: String,
        stackTrace: String = "",
        simulatedFlag: Boolean = simulated,
    ): DiagnosticReport {
        val now = System.currentTimeMillis()
        val cleanDescription = PrivacyFilter.sanitize(description, 2_000)
        val cleanTrace = PrivacyFilter.sanitize(stackTrace, 12_000)
        val report = DiagnosticReport(
            id = UUID.randomUUID().toString(),
            createdAtMs = now,
            category = category,
            module = module,
            description = cleanDescription,
            simulated = simulatedFlag,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            buildDate = BuildConfig.BUILD_DATE,
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            deviceManufacturer = Build.MANUFACTURER ?: "",
            androidRelease = Build.VERSION.RELEASE ?: "",
            sdkInt = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS?.joinToString(", ") ?: "",
            usbHostSupported = usbHostSupportText(),
            usb = PrivacyFilter.sanitizeMap(usbSnapshot),
            protocol = protocolExchanges.toList(),
            steps = PrivacyFilter.sanitizeSteps(events.toList()),
            stackTrace = cleanTrace,
            fingerprint = Fingerprint.compute(category, module, cleanDescription, cleanTrace),
        )
        writeStoredReport(report, ReportUploadState(report.id))
        pruneOldReports()
        return report
    }

    fun usbHostSupportText(): String =
        if (appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) "sim" else "não informado pelo aparelho"

    @Synchronized
    private fun pruneOldReports() {
        val all = listReports()
        if (all.size <= MAX_REPORTS) return
        // Remove primeiro os já enviados, dos mais antigos para os mais novos.
        val toRemove = all.filter { it.state.status == ReportStatus.SENT }
            .sortedBy { it.report.createdAtMs }
            .take(all.size - MAX_REPORTS)
        toRemove.forEach { deleteReport(it.report.id) }
        val remaining = listReports()
        if (remaining.size > MAX_REPORTS) {
            remaining.sortedBy { it.report.createdAtMs }
                .take(remaining.size - MAX_REPORTS)
                .forEach { deleteReport(it.report.id) }
        }
    }

    /** Cria um relatório e agenda o envio automático (sempre ligado a partir da 0.3.2). */
    fun report(category: String, module: String, description: String, throwable: Throwable? = null): DiagnosticReport {
        val trace = throwable?.stackTraceToString() ?: ""
        val report = createReport(category, module, description, trace)
        if (uploader.isConfigured) {
            DiagnosticsUploadJobService.scheduleNow(appContext)
        }
        return report
    }

    @Synchronized
    fun listReports(): List<StoredReport> {
        val files = reportsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            try {
                parseStored(file.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.report.createdAtMs }
    }

    @Synchronized
    fun reportCount(): Int = listReports().size

    @Synchronized
    fun pendingCount(): Int = listReports().count { it.state.status != ReportStatus.SENT }

    @Synchronized
    fun deleteReport(id: String) {
        File(reportsDir, "${id.replace(Regex("[^A-Za-z0-9_\\-]"), "_")}.json").delete()
    }

    @Synchronized
    fun clearSentReports() {
        for (stored in listReports()) {
            if (stored.state.status == ReportStatus.SENT) deleteReport(stored.report.id)
        }
    }

    @Synchronized
    fun clearAllReports() {
        for (stored in listReports()) {
            deleteReport(stored.report.id)
        }
    }

    /**
     * Envia relatórios pendentes que estejam no horário (política de novas tentativas).
     * [forceAll] ignora o horário e tenta todos os pendentes.
     * Retorna a quantidade enviada nesta chamada.
     * Sincronizado: o Job periódico e o envio imediato podem rodar ao mesmo tempo;
     * a serialização evita enviar o mesmo relatório duas vezes.
     */
    @Synchronized
    fun uploadPending(forceAll: Boolean): UploadSummary {
        if (!uploader.isConfigured) {
            return UploadSummary(0, 0, "Serviço de diagnóstico não configurado neste build.")
        }
        var sent = 0
        var failed = 0
        var lastError = ""
        val now = System.currentTimeMillis()
        val pending = synchronized(this) { listReports().filter { it.state.status != ReportStatus.SENT } }
        for (stored in pending) {
            val state = synchronized(this) { stateOf(stored.report.id) ?: stored.state }
            if (!forceAll && !RetryPolicy.isDue(state, now)) continue
            if (state.attempts > 0 && !RetryPolicy.shouldRetry(state.attempts)) {
                markFailed(state.reportId, "Número máximo de tentativas atingido.")
                continue
            }
            val newState = state.copy(
                attempts = state.attempts + 1,
                lastAttemptMs = System.currentTimeMillis(),
            )
            when (val outcome = uploader.upload(stored.report, settings.installationId)) {
                is UploadOutcome.Success -> {
                    saveState(
                        newState.copy(
                            status = ReportStatus.SENT,
                            issueNumber = outcome.issueNumber,
                            issueUrl = outcome.issueUrl,
                            lastError = "",
                        ),
                    )
                    sent++
                }
                is UploadOutcome.Retryable -> {
                    saveState(newState.copy(status = ReportStatus.PENDING, lastError = outcome.message))
                    failed++
                    lastError = outcome.message
                }
                is UploadOutcome.Permanent -> {
                    saveState(newState.copy(status = ReportStatus.FAILED, lastError = outcome.message))
                    failed++
                    lastError = outcome.message
                }
            }
        }
        return UploadSummary(sent, failed, lastError)
    }

    /**
     * Envia um relatório específico agora, sem esperar o horário da política de novas tentativas.
     * Usado quando o usuário confere a prévia e escolhe "Enviar agora".
     */
    @Synchronized
    fun uploadReport(reportId: String, forceAll: Boolean = true): UploadSummary {
        if (!uploader.isConfigured) {
            return UploadSummary(0, 0, "Serviço de diagnóstico não configurado neste build.")
        }
        val stored = synchronized(this) { listReports().firstOrNull { it.report.id == reportId } }
            ?: return UploadSummary(0, 0, "Relatório não encontrado no aparelho.")
        val state = synchronized(this) { stateOf(reportId) ?: stored.state }
        if (state.status == ReportStatus.SENT && !forceAll) {
            return UploadSummary(0, 0, "Relatório já enviado.")
        }
        val newState = state.copy(
            attempts = state.attempts + 1,
            lastAttemptMs = System.currentTimeMillis(),
        )
        return when (val outcome = uploader.upload(stored.report, settings.installationId)) {
            is UploadOutcome.Success -> {
                saveState(
                    newState.copy(
                        status = ReportStatus.SENT,
                        issueNumber = outcome.issueNumber,
                        issueUrl = outcome.issueUrl,
                        lastError = "",
                    ),
                )
                UploadSummary(1, 0, "")
            }
            is UploadOutcome.Retryable -> {
                saveState(newState.copy(status = ReportStatus.PENDING, lastError = outcome.message))
                UploadSummary(0, 1, outcome.message)
            }
            is UploadOutcome.Permanent -> {
                saveState(newState.copy(status = ReportStatus.FAILED, lastError = outcome.message))
                UploadSummary(0, 1, outcome.message)
            }
        }
    }

    @Synchronized
    private fun markFailed(reportId: String, message: String) {
        val state = stateOf(reportId) ?: return
        saveState(state.copy(status = ReportStatus.FAILED, lastError = message))
    }

    @Synchronized
    private fun stateOf(reportId: String): ReportUploadState? {
        val file = reportFile(reportId)
        if (!file.exists()) return null
        return try {
            parseStored(file.readText(Charsets.UTF_8)).state
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    private fun saveState(state: ReportUploadState) {
        val file = reportFile(state.reportId)
        if (!file.exists()) return
        try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            root.put("state", stateToJson(state))
            file.writeText(root.toString(2), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    @Synchronized
    private fun writeStoredReport(report: DiagnosticReport, state: ReportUploadState) {
        val root = JSONObject()
            .put("report", reportToJson(report))
            .put("state", stateToJson(state))
        reportFile(report.id).writeText(root.toString(2), Charsets.UTF_8)
    }

    private fun reportFile(id: String): File =
        File(reportsDir, "${id.replace(Regex("[^A-Za-z0-9_\\-]"), "_")}.json")

    private fun parseStored(text: String): StoredReport {
        val root = JSONObject(text)
        val report = reportFromJson(root.getJSONObject("report"))
        val state = stateFromJson(root.optJSONObject("state"), report.id)
        return StoredReport(report, state)
    }

    companion object {
        const val MAX_REPORTS = 60

        fun reportToJson(r: DiagnosticReport): JSONObject = JSONObject().apply {
            put("report_id", r.id)
            put("created_at", ReportFormat.isoUtc(r.createdAtMs))
            put("created_at_ms", r.createdAtMs)
            put("category", r.category)
            put("module", r.module)
            put("description", r.description)
            put("simulated", r.simulated)
            put("fingerprint", r.fingerprint)
            put(
                "app",
                JSONObject()
                    .put("version_name", r.appVersionName)
                    .put("version_code", r.appVersionCode)
                    .put("build_date", r.buildDate),
            )
            put(
                "device",
                JSONObject()
                    .put("manufacturer", r.deviceManufacturer)
                    .put("model", r.deviceModel)
                    .put("android", r.androidVersion)
                    .put("android_release", r.androidRelease)
                    .put("sdk_int", r.sdkInt)
                    .put("abis", r.abis)
                    .put("usb_host", r.usbHostSupported),
            )
            put("usb", JSONObject(r.usb))
            put(
                "protocol",
                JSONArray().apply {
                    r.protocol.forEach {
                        put(
                            JSONObject()
                                .put("command", it.command)
                                .put("response", it.response)
                                .put("duration_ms", it.durationMs)
                                .put("note", it.note),
                        )
                    }
                },
            )
            put(
                "steps",
                JSONArray().apply {
                    r.steps.forEach {
                        put(
                            JSONObject()
                                .put("ts", it.timestampMs)
                                .put("type", it.type)
                                .put("module", it.module)
                                .put("message", it.message)
                                .put("detail", JSONObject(it.detail)),
                        )
                    }
                },
            )
            put("stack_trace", r.stackTrace)
        }

        fun reportFromJson(o: JSONObject): DiagnosticReport {
            val app = o.optJSONObject("app") ?: JSONObject()
            val device = o.optJSONObject("device") ?: JSONObject()
            val usbObj = o.optJSONObject("usb") ?: JSONObject()
            val usb = usbObj.keys().asSequence().associateWith { usbObj.optString(it) }
            val protocol = ArrayList<ProtocolExchange>()
            val protocolArr = o.optJSONArray("protocol") ?: JSONArray()
            for (i in 0 until protocolArr.length()) {
                val p = protocolArr.getJSONObject(i)
                protocol.add(
                    ProtocolExchange(
                        command = p.optString("command"),
                        response = p.optString("response"),
                        durationMs = p.optLong("duration_ms"),
                        note = p.optString("note"),
                    ),
                )
            }
            val steps = ArrayList<DiagnosticEvent>()
            val stepsArr = o.optJSONArray("steps") ?: JSONArray()
            for (i in 0 until stepsArr.length()) {
                val s = stepsArr.getJSONObject(i)
                val detailObj = s.optJSONObject("detail") ?: JSONObject()
                val detail = detailObj.keys().asSequence().associateWith { detailObj.optString(it) }
                steps.add(
                    DiagnosticEvent(
                        timestampMs = s.optLong("ts"),
                        type = s.optString("type"),
                        module = s.optString("module"),
                        message = s.optString("message"),
                        detail = detail,
                    ),
                )
            }
            return DiagnosticReport(
                id = o.getString("report_id"),
                createdAtMs = o.optLong("created_at_ms", System.currentTimeMillis()),
                category = o.optString("category"),
                module = o.optString("module"),
                description = o.optString("description"),
                simulated = o.optBoolean("simulated"),
                appVersionName = app.optString("version_name"),
                appVersionCode = app.optInt("version_code"),
                buildDate = app.optString("build_date"),
                androidVersion = device.optString("android"),
                deviceModel = device.optString("model"),
                deviceManufacturer = device.optString("manufacturer", ""),
                androidRelease = device.optString("android_release", ""),
                sdkInt = device.optInt("sdk_int", 0),
                abis = device.optString("abis", ""),
                usbHostSupported = device.optString("usb_host", ""),
                usb = usb,
                protocol = protocol,
                steps = steps,
                stackTrace = o.optString("stack_trace"),
                fingerprint = o.optString("fingerprint"),
            )
        }

        fun stateToJson(s: ReportUploadState): JSONObject = JSONObject().apply {
            put("status", s.status.name)
            put("attempts", s.attempts)
            put("last_attempt_ms", s.lastAttemptMs)
            put("issue_number", s.issueNumber ?: JSONObject.NULL)
            put("issue_url", s.issueUrl)
            put("last_error", s.lastError)
        }

        fun stateFromJson(o: JSONObject?, reportId: String): ReportUploadState {
            if (o == null) return ReportUploadState(reportId)
            val status = try {
                ReportStatus.valueOf(o.optString("status", "PENDING"))
            } catch (_: Exception) {
                ReportStatus.PENDING
            }
            return ReportUploadState(
                reportId = reportId,
                status = status,
                attempts = o.optInt("attempts"),
                lastAttemptMs = o.optLong("last_attempt_ms"),
                issueNumber = if (o.isNull("issue_number")) null else o.optInt("issue_number"),
                issueUrl = o.optString("issue_url"),
                lastError = o.optString("last_error"),
            )
        }
    }
}

data class StoredReport(val report: DiagnosticReport, val state: ReportUploadState)

data class UploadSummary(val sent: Int, val failed: Int, val message: String)
