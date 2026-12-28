package br.org.antennalab.updater

import org.json.JSONObject

/** Lê o manifesto update.json publicado nas GitHub Releases. */
object JsonUpdateManifestParser : UpdateManifestParser {
    override fun parse(json: String): UpdateManifest {
        val root = try {
            JSONObject(json)
        } catch (exc: Exception) {
            throw IllegalArgumentException("JSON inválido: ${exc.message}")
        }
        return ManifestValidator.validate(
            UpdateManifest(
                versionCode = root.optInt("versionCode", -1),
                versionName = root.optString("versionName").trim(),
                apkUrl = root.optString("apkUrl").trim(),
                sha256 = root.optString("sha256").trim(),
                sizeBytes = root.optLong("sizeBytes", -1),
                releaseNotes = root.optString("releaseNotes").trim(),
                publishedAt = root.optString("publishedAt").trim(),
            ),
        )
    }
}
