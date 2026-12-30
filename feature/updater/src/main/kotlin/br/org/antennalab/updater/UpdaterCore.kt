package br.org.antennalab.updater

import java.security.MessageDigest

data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val releaseNotes: String,
    val publishedAt: String = "",
)

sealed class UpdateCheckResult {
    data object NotConfigured : UpdateCheckResult()
    data class UpToDate(val manifest: UpdateManifest? = null) : UpdateCheckResult()
    data class Available(val manifest: UpdateManifest) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

interface UpdateManifestParser {
    fun parse(json: String): UpdateManifest
}

class UpdateChecker(
    private val manifestUrl: String,
    private val currentVersionCode: Int,
    private val fetchText: (String) -> String,
    private val parser: UpdateManifestParser,
    private val allowInsecureHttp: Boolean = false,
) {
    fun check(): UpdateCheckResult {
        val url = manifestUrl.trim()
        if (url.isEmpty()) return UpdateCheckResult.NotConfigured
        if (!url.startsWith("https://") && !(allowInsecureHttp && url.startsWith("http://"))) {
            return UpdateCheckResult.Error("Endereço de atualização inválido: use HTTPS.")
        }
        val raw = try {
            fetchText(url)
        } catch (exc: Exception) {
            return UpdateCheckResult.Error("Não foi possível consultar atualizações: ${describeNetworkError(exc)}")
        }
        val manifest = try {
            parser.parse(raw)
        } catch (exc: Exception) {
            return UpdateCheckResult.Error("Arquivo de atualização inválido: ${exc.message ?: "formato desconhecido"}")
        }
        if (!manifest.apkUrl.startsWith("https://") && !(allowInsecureHttp && manifest.apkUrl.startsWith("http://"))) {
            return UpdateCheckResult.Error("Endereço do APK inválido: use HTTPS.")
        }
        return if (manifest.versionCode > currentVersionCode) {
            UpdateCheckResult.Available(manifest)
        } else {
            UpdateCheckResult.UpToDate(manifest)
        }
    }
}

/** Traduz a falha de rede para linguagem simples e mantém o detalhe técnico para o diagnóstico. */
private fun describeNetworkError(exc: Exception): String {
    val raw = exc.message ?: exc.javaClass.simpleName
    val text = raw.lowercase()
    val technical = "(detalhe: $raw)"
    return when {
        exc is java.net.UnknownHostException || text.contains("unable to resolve host") ||
            text.contains("no address associated") || text.contains("name or service not known") ->
            "sem conexão com a internet: não foi possível encontrar o servidor de atualizações " +
                "$technical. Verifique a rede e tente de novo."
        exc is java.net.SocketTimeoutException || text.contains("timed out") || text.contains("timeout") ->
            "tempo esgotado ao acessar o servidor de atualizações $technical. Verifique a rede e tente de novo."
        exc is java.net.ConnectException || text.contains("failed to connect") ||
            text.contains("connection refused") ->
            "não foi possível conectar ao servidor de atualizações $technical. Verifique a rede e tente de novo."
        else -> raw
    }
}

object Sha256 {
    fun hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun verify(bytes: ByteArray, expectedSha256: String, expectedSizeBytes: Long? = null): Boolean {
        if (expectedSizeBytes != null && expectedSizeBytes >= 0 && bytes.size.toLong() != expectedSizeBytes) {
            return false
        }
        val expected = expectedSha256.trim().lowercase()
        if (!Regex("^[0-9a-f]{64}$").matches(expected)) return false
        return hex(bytes) == expected
    }
}

object ManifestValidator {
    const val MAX_APK_BYTES = 150L * 1024 * 1024

    /**
     * Valida os campos do manifesto. Usado pelo parser do app (que lê JSON) e pelos testes.
     */
    fun validate(manifest: UpdateManifest): UpdateManifest {
        require(manifest.versionCode > 0) { "Campo versionCode ausente ou inválido." }
        require(manifest.versionName.isNotBlank()) { "Campo versionName ausente." }
        require(manifest.apkUrl.startsWith("https://") || manifest.apkUrl.startsWith("http://")) {
            "Campo apkUrl ausente ou inválido."
        }
        require(Regex("^[0-9a-fA-F]{64}$").matches(manifest.sha256.trim())) {
            "Campo sha256 deve ter 64 caracteres hexadecimais."
        }
        require(manifest.sizeBytes in 1..MAX_APK_BYTES) { "Campo sizeBytes ausente ou fora do limite." }
        return manifest.copy(sha256 = manifest.sha256.trim().lowercase())
    }
}
