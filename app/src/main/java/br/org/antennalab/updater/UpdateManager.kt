package br.org.antennalab.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import br.org.antennalab.BuildConfig
import br.org.antennalab.data.SettingsStore
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.diagnostics.DiagnosticsManager
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Consulta, download, verificação e instalação de atualizações via GitHub Releases. */
class UpdateManager(
    private val context: Context,
    private val settings: SettingsStore,
    private val diagnostics: DiagnosticsManager,
) {
    private val parser: UpdateManifestParser = JsonUpdateManifestParser

    private fun checker(): UpdateChecker = UpdateChecker(
        manifestUrl = BuildConfig.UPDATE_MANIFEST_URL,
        currentVersionCode = BuildConfig.VERSION_CODE,
        fetchText = { url -> httpGetText(url, 20_000) },
        parser = parser,
        allowInsecureHttp = BuildConfig.DEBUG,
    )

    fun checkNow(): UpdateCheckResult {
        val result = checker().check()
        settings.updateLastCheckMs = System.currentTimeMillis()
        when (result) {
            is UpdateCheckResult.Available -> {
                settings.updateAvailableJson = manifestToJson(result.manifest)
                diagnostics.event(
                    "update_available",
                    "feature.updater",
                    "Atualização disponível: ${result.manifest.versionName} (código ${result.manifest.versionCode}).",
                )
            }
            is UpdateCheckResult.UpToDate -> {
                settings.updateAvailableJson = ""
                diagnostics.event("update_checked", "feature.updater", "Aplicativo já está na versão mais recente.")
            }
            is UpdateCheckResult.NotConfigured ->
                diagnostics.event("update_checked", "feature.updater", "Atualizador não configurado neste build.")
            is UpdateCheckResult.Error -> {
                diagnostics.report(
                    DiagnosticsCategory.UPDATE_ERROR,
                    "feature.updater",
                    "Falha ao verificar atualização: ${result.message}",
                )
            }
        }
        return result
    }

    fun availableManifest(): UpdateManifest? {
        val raw = settings.updateAvailableJson
        if (raw.isBlank()) return null
        return try {
            parser.parse(raw).takeIf { it.versionCode > BuildConfig.VERSION_CODE }
        } catch (_: Exception) {
            null
        }
    }

    fun currentVersionText(): String = "${BuildConfig.VERSION_NAME} (código ${BuildConfig.VERSION_CODE})"

    sealed class DownloadOutcome {
        data class Ready(val file: File) : DownloadOutcome()
        data class Failed(val message: String) : DownloadOutcome()
    }

    /** Baixa o APK e verifica tamanho e SHA-256. */
    fun downloadAndVerify(manifest: UpdateManifest, onProgress: (String) -> Unit = {}): DownloadOutcome {
        val dir = context.filesDir.resolve("updates").apply { mkdirs() }
        val target = File(dir, "antennalab-${manifest.versionCode}.apk")
        if (target.exists()) {
            val bytes = target.readBytes()
            if (Sha256.verify(bytes, manifest.sha256, manifest.sizeBytes)) {
                return DownloadOutcome.Ready(target)
            }
            target.delete()
        }
        val part = File(dir, "antennalab-${manifest.versionCode}.apk.part")
        try {
            onProgress("Baixando atualização ${manifest.versionName}…")
            val connection = URL(manifest.apkUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "AntennaLab-Updater/${BuildConfig.VERSION_NAME}")
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.disconnect()
                val message = "Download falhou: HTTP $code."
                reportUpdateError(message)
                return DownloadOutcome.Failed(message)
            }
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > ManifestValidator.MAX_APK_BYTES) {
                            disconnectQuietly(connection)
                            part.delete()
                            val message = "Arquivo de atualização grande demais."
                            reportUpdateError(message)
                            return DownloadOutcome.Failed(message)
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            connection.disconnect()
            val bytes = part.readBytes()
            if (!Sha256.verify(bytes, manifest.sha256, manifest.sizeBytes)) {
                part.delete()
                val message = "Falha na verificação de integridade do APK (tamanho ou SHA-256 divergente)."
                reportUpdateError(message)
                return DownloadOutcome.Failed(message)
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.delete()
                val message = "Não foi possível guardar o APK baixado."
                reportUpdateError(message)
                return DownloadOutcome.Failed(message)
            }
            diagnostics.event("update_downloaded", "feature.updater", "APK ${manifest.versionName} baixado e verificado (SHA-256).")
            return DownloadOutcome.Ready(target)
        } catch (exc: Exception) {
            part.delete()
            val message = "Falha no download da atualização: ${exc.message ?: exc.javaClass.simpleName}"
            diagnostics.report(DiagnosticsCategory.UPDATE_ERROR, "feature.updater", message, exc)
            return DownloadOutcome.Failed(message)
        }
    }

    fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings() {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (exc: Exception) {
            diagnostics.report(
                DiagnosticsCategory.UPDATE_ERROR,
                "feature.updater",
                "Não foi possível abrir a tela de permissão de instalação: ${exc.message}",
                exc,
            )
        }
    }

    fun install(file: File): String? {
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            diagnostics.event("update_install_requested", "feature.updater", "Instalador do Android aberto para ${file.name}.")
            null
        } catch (exc: Exception) {
            val message = "Não foi possível abrir o instalador: ${exc.message}"
            diagnostics.report(DiagnosticsCategory.UPDATE_ERROR, "feature.updater", message, exc)
            message
        }
    }

    private fun reportUpdateError(message: String) {
        diagnostics.report(DiagnosticsCategory.UPDATE_ERROR, "feature.updater", message)
    }

    private fun manifestToJson(m: UpdateManifest): String = JSONObject()
        .put("versionCode", m.versionCode)
        .put("versionName", m.versionName)
        .put("apkUrl", m.apkUrl)
        .put("sha256", m.sha256)
        .put("sizeBytes", m.sizeBytes)
        .put("releaseNotes", m.releaseNotes)
        .put("publishedAt", m.publishedAt)
        .toString()

    private fun disconnectQuietly(connection: HttpURLConnection) {
        try {
            connection.disconnect()
        } catch (_: Exception) {
        }
    }

    companion object {
        fun httpGetText(url: String, timeoutMs: Int): String {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = timeoutMs
                connection.readTimeout = timeoutMs
                connection.requestMethod = "GET"
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("User-Agent", "AntennaLab-Updater/${BuildConfig.VERSION_NAME}")
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
    }
}
