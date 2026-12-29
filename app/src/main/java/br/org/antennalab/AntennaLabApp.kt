package br.org.antennalab

import android.app.Application
import br.org.antennalab.data.HistoryStore
import br.org.antennalab.data.SettingsStore
import br.org.antennalab.diagnostics.DiagnosticsCategory
import br.org.antennalab.diagnostics.DiagnosticsManager
import br.org.antennalab.diagnostics.DiagnosticsUploadJobService
import br.org.antennalab.diagnostics.DiagnosticsUploader
import br.org.antennalab.updater.UpdateJobService
import br.org.antennalab.updater.UpdateManager

class AntennaLabApp : Application() {

    lateinit var settings: SettingsStore
        private set
    lateinit var history: HistoryStore
        private set
    lateinit var diagnostics: DiagnosticsManager
        private set
    lateinit var updater: UpdateManager
        private set
    lateinit var controller: LabController
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        val now = System.currentTimeMillis()
        if (settings.firstLaunchMs == 0L) settings.firstLaunchMs = now
        val previousOpen = settings.lastOpenMs
        settings.lastOpenMs = now

        val uploader = DiagnosticsUploader(BuildConfig.DIAGNOSTICS_ENDPOINT)
        diagnostics = DiagnosticsManager(this, settings, uploader)
        history = HistoryStore(this)
        updater = UpdateManager(this, settings, diagnostics)
        controller = LabController(this)

        installCrashHandler()
        diagnostics.startSession()
        diagnostics.event(
            "app_state",
            "app",
            "Primeira inicialização: ${if (settings.firstLaunchMs == now) "sim" else "não"}; " +
                "abertura anterior: ${if (previousOpen == 0L) "nenhuma" else previousOpen.toString()}.",
        )

        // O envio automático de diagnósticos fica sempre ligado (a partir da 0.3.2).
        DiagnosticsUploadJobService.schedule(this)
        if (uploader.isConfigured) {
            DiagnosticsUploadJobService.scheduleNow(this)
        }
        UpdateJobService.schedulePeriodic(this, settings.updateAutoCheck)
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                diagnostics.createReport(
                    category = DiagnosticsCategory.CRASH,
                    module = "app",
                    description = "Exceção não tratada em ${thread.name}: " +
                        "${throwable.javaClass.simpleName}: ${throwable.message}",
                    stackTrace = throwable.stackTraceToString(),
                    simulatedFlag = controller.isSimulated,
                )
            } catch (_: Exception) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
