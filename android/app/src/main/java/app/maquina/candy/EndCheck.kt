package app.maquina.candy

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Aviso de fim de ciclo. Qualquer leitura de um ciclo a correr (com a app aberta, seja quem for que o iniciou) arma/atualiza:
 * - [EndCheck.arm] e chamado por MainViewModel.refresh (e no arranque/retoma a partir da app);
 * - agenda UMA verificacao (WorkManager, trabalho unico) para a hora estimada de fim;
 * - nao ha trabalho periodico nem leitura em segundo plano.
 */
object EndCheck {
    const val WORK_NAME = "maquina-end-check"
    const val RETRY_MS = 10 * 60_000L
    const val MAX_RETRIES = 3
    private const val CHANNEL = "fim"

    /** Guarda a marca "iniciei eu" e agenda a unica verificacao para endAtMs. */
    fun arm(ctx: Context, endAtMs: Long, program: String) {
        Store(ctx).setEndFlag(endAtMs, program)
        scheduleAt(ctx, endAtMs)
    }

    /** Parar (ou ciclo que nao e meu): apaga a marca e cancela a verificacao. */
    fun clear(ctx: Context) {
        Store(ctx).clearEndFlag()
        WorkManager.getInstance(ctx).cancelUniqueWork(WORK_NAME)
    }

    fun scheduleAt(ctx: Context, atMs: Long) {
        val delay = maxOf(0L, atMs - System.currentTimeMillis())
        val req = OneTimeWorkRequestBuilder<EndCheckWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }

    fun notify(ctx: Context, id: Int, title: String, text: String) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Fim da lavagem", NotificationManager.IMPORTANCE_HIGH))
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title).setContentText(text)
            .setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).build()
        nm.notify(id, n)
    }
}

class EndCheckWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val store = Store(ctx)
        if (store.endAtMs == 0L) return Result.success() // sem marca: nao ha nada a avisar
        val program = store.endProgram.ifEmpty { "Lavagem" }
        val v = Machine(store).read()
        when {
            v.online && (v.mode == Mode.IDLE || v.mode == Mode.END) -> {
                EndCheck.notify(ctx, 1, "Lavagem terminada", "$program terminou. Pode retirar a roupa.")
                store.clearEndFlag()
            }
            v.online && v.mode == Mode.ERROR -> {
                EndCheck.notify(ctx, 1, "A máquina parou com erro", v.problem)
                store.clearEndFlag()
            }
            v.online -> { // ainda a correr (ou em pausa): nova verificacao para o novo tempo restante + 1 min
                val next = System.currentTimeMillis() + v.remainingSec * 1000L + 60_000L
                store.endAtMs = next
                store.endFailures = 0
                EndCheck.scheduleAt(ctx, next)
            }
            else -> { // inacessivel (fora de casa): repetir de 10 em 10 min, no maximo 3 vezes
                val n = store.endFailures + 1
                if (n > EndCheck.MAX_RETRIES) {
                    EndCheck.notify(ctx, 1, "Lavagem", "Não consegui confirmar o fim da lavagem ($program).")
                    store.clearEndFlag()
                } else {
                    store.endFailures = n
                    EndCheck.scheduleAt(ctx, System.currentTimeMillis() + EndCheck.RETRY_MS)
                }
            }
        }
        return Result.success()
    }
}
