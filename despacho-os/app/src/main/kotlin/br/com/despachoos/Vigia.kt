package br.com.despachoos

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper

/** De 15 em 15 minutos, mesmo com o app fechado, confere se o Android ainda entrega as notificações e religa a leitura se parou. */
class Vigia : JobService() {
    private val fila = Handler(Looper.getMainLooper())

    override fun onStartJob(p: JobParameters): Boolean {
        // O processo pode ter acabado de nascer: dá tempo de o Android ligar o serviço sozinho antes de concluir que parou.
        fila.postDelayed({ GroupListener.verificar(this) }, GroupListener.TOLERANCIA)
        fila.postDelayed({ jobFinished(p, false) }, GroupListener.TOLERANCIA * 2)
        return true
    }

    override fun onStopJob(p: JobParameters): Boolean { fila.removeCallbacksAndMessages(null); return true }

    companion object {
        fun agendar(c: Context) {
            val s = c.getSystemService(JobScheduler::class.java)
            if (!BuildConfig.LEITURA || s.getPendingJob(1) != null) return
            runCatching { s.schedule(JobInfo.Builder(1, ComponentName(c, Vigia::class.java)).setPeriodic(15 * 60_000L).setPersisted(true).build()) }
        }
    }
}
