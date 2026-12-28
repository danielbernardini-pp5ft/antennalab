package br.org.antennalab.updater

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import br.org.antennalab.AntennaLabApp

/** Verificação periódica de atualizações em segundo plano (JobScheduler). */
class UpdateJobService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as AntennaLabApp
        Thread {
            try {
                app.updater.checkNow()
            } catch (_: Exception) {
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_PERIODIC = 9101
        private const val PERIOD_MS = 12 * 60 * 60 * 1000L

        fun schedulePeriodic(context: Context, enabled: Boolean) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            if (!enabled) {
                scheduler.cancel(JOB_PERIODIC)
                return
            }
            val job = JobInfo.Builder(JOB_PERIODIC, ComponentName(context, UpdateJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setPeriodic(PERIOD_MS)
                .build()
            scheduler.schedule(job)
        }
    }
}
