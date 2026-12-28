package br.org.antennalab.diagnostics

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import br.org.antennalab.AntennaLabApp

/** Envio em segundo plano da fila de relatórios quando houver conectividade. */
class DiagnosticsUploadJobService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as AntennaLabApp
        Thread {
            try {
                val summary = app.diagnostics.uploadPending(forceAll = false)
                app.diagnostics.event(
                    DiagnosticsCategory.DIAGNOSTICS_UPLOAD,
                    "feature.diagnostics",
                    "Fila processada: enviados ${summary.sent}, falhas ${summary.failed}.",
                )
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_PERIODIC = 9001
        private const val JOB_NOW = 9002
        private const val PERIOD_MS = 6 * 60 * 60 * 1000L

        fun schedule(context: Context, autoSend: Boolean) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            if (!autoSend) {
                scheduler.cancel(JOB_PERIODIC)
                scheduler.cancel(JOB_NOW)
                return
            }
            val periodic = JobInfo.Builder(
                JOB_PERIODIC,
                ComponentName(context, DiagnosticsUploadJobService::class.java),
            )
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setPeriodic(PERIOD_MS)
                .build()
            scheduler.schedule(periodic)
        }

        fun scheduleNow(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            val now = JobInfo.Builder(
                JOB_NOW,
                ComponentName(context, DiagnosticsUploadJobService::class.java),
            )
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(0)
                .build()
            scheduler.schedule(now)
        }
    }
}
