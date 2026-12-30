package br.org.antennalab.ui

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import br.org.antennalab.BuildConfig
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.updater.UpdateCheckResult
import br.org.antennalab.updater.UpdateManifest
import br.org.antennalab.updater.UpdateManager

class UpdateActivity : AppCompatActivity() {

    private lateinit var screen: ScreenBuilder
    private lateinit var versionView: TextView
    private lateinit var availableView: TextView
    private lateinit var progressView: TextView
    private lateinit var checkButton: Button
    private lateinit var installButton: Button
    private var busy = false
    private var manifest: UpdateManifest? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = ScreenBuilder(this, "Atualização do aplicativo")
        screen.addText(
            "O aplicativo consulta o manifesto de atualização publicado nas GitHub Releases, " +
                "baixa o APK por HTTPS, confere tamanho, SHA-256 e a assinatura da versão instalada, " +
                "e abre o instalador do Android. A instalação sempre depende da sua confirmação no sistema " +
                "e mantém o histórico, as configurações e os diagnósticos guardados no aparelho. " +
                "Se o Google Play Protect mostrar \"Este app ainda não foi analisado\", toque em Verificar app; " +
                "se a instalação falhar, toque em Baixar e instalar atualização de novo (a segunda tentativa costuma instalar).",
        )
        versionView = screen.addText("", focusable = true)
        availableView = screen.addText("", focusable = true)
        checkButton = screen.addButton("Verificar atualizações agora") { checkNow() }
        installButton = screen.addButton("Baixar e instalar atualização") { downloadAndInstall() }
        progressView = screen.addText("", focusable = true, liveRegion = true)
        screen.attach()
    }

    override fun onResume() {
        super.onResume()
        manifest = antennaApp().updater.availableManifest()
        refresh()
    }

    private fun refresh() {
        val app = antennaApp()
        val current = app.updater.currentVersionText()
        versionView.text = "Versão instalada: $current.\n" +
            "Endereço do manifesto: ${BuildConfig.UPDATE_MANIFEST_URL}."
        val m = manifest
        availableView.text = if (m == null) {
            "Nenhuma atualização conhecida. Toque em Verificar atualizações agora."
        } else {
            buildString {
                append("Atualização disponível: versão ${m.versionName} (código ${m.versionCode}).\n")
                append("Tamanho: ${String.format(java.util.Locale.US, "%.2f", m.sizeBytes / (1024.0 * 1024.0))} MB.\n")
                append("SHA-256: ${m.sha256}.\n")
                if (m.publishedAt.isNotBlank()) append("Publicada em: ${m.publishedAt}.\n")
                append("Alterações: ${m.releaseNotes.ifBlank { "sem notas" }}")
            }
        }
        installButton.isEnabled = !busy && m != null
        checkButton.isEnabled = !busy
    }

    private fun checkNow() {
        if (busy) return
        busy = true
        refresh()
        progressView.text = "Consultando atualizações…"
        Thread {
            val result = antennaApp().updater.checkNow()
            runOnUiThread {
                busy = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                when (result) {
                    is UpdateCheckResult.Available -> {
                        manifest = result.manifest
                        progressView.text = "Nova versão ${result.manifest.versionName} disponível. Toque em Baixar e instalar atualização."
                    }
                    is UpdateCheckResult.UpToDate ->
                        progressView.text = "O aplicativo já está na versão mais recente."
                    is UpdateCheckResult.NotConfigured ->
                        progressView.text = "Atualizador não configurado neste build."
                    is UpdateCheckResult.Error ->
                        progressView.text = "Falha ao verificar atualização: ${result.message}. O erro foi registrado no Diagnóstico."
                }
                progressView.announceForAccessibility(progressView.text.toString())
                refresh()
            }
        }.start()
    }

    private fun downloadAndInstall() {
        val m = manifest ?: return
        if (busy) return
        val app = antennaApp()
        if (!app.updater.canInstallPackages()) {
            progressView.text = "Permita a instalação de aplicativos desconhecidos para o AntennaLab nas configurações do Android e toque novamente."
            app.updater.openInstallPermissionSettings()
            return
        }
        busy = true
        refresh()
        progressView.text = "Baixando e verificando o APK…"
        Thread {
            val outcome = app.updater.downloadAndVerify(m) { message ->
                runOnUiThread { progressView.text = message }
            }
            runOnUiThread {
                busy = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                when (outcome) {
                    is UpdateManager.DownloadOutcome.Ready -> {
                        val signatureError = app.updater.verifyApkSignature(outcome.file)
                        if (signatureError != null) {
                            app.diagnostics.report(
                                DiagnosticsCategory.UPDATE_ERROR,
                                "feature.updater",
                                "Atualização bloqueada: $signatureError",
                            )
                            progressView.text = "Falha: $signatureError"
                        } else {
                            val error = app.updater.install(outcome.file)
                            progressView.text = error ?: "Arquivo verificado. O instalador do Android foi aberto; " +
                                "confirme a instalação. Se o Google Play Protect aparecer, toque em Verificar app; " +
                                "se a instalação falhar, toque em Baixar e instalar atualização de novo."
                        }
                    }
                    is UpdateManager.DownloadOutcome.Failed -> {
                        progressView.text = "Falha: ${outcome.message}. O erro foi registrado no Diagnóstico."
                    }
                }
                progressView.announceForAccessibility(progressView.text.toString())
                refresh()
            }
        }.start()
    }
}
