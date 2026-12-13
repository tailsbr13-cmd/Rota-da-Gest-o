package br.com.rotadagestao.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import br.com.rotadagestao.MainActivity
import br.com.rotadagestao.R
import br.com.rotadagestao.data.AutoBackup
import br.com.rotadagestao.data.MonthlyClosingEntity
import br.com.rotadagestao.data.Repository
import br.com.rotadagestao.data.Settings
import br.com.rotadagestao.domain.Formats
import java.util.concurrent.TimeUnit

object Notifications {
    const val CHANNEL_CLOSING = "fechamento_mensal"
    const val CHANNEL_GPS = "rastreamento_gps"
    const val EXTRA_OPEN_PERIOD = "open_period"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_CLOSING, "Fechamento mensal", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Resumo financeiro do mês anterior, todo dia 1º"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_GPS, "Rastreamento de viagem (GPS)", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Mostrado enquanto o GPS mede a distância da viagem"
            }
        )
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun showClosing(context: Context, c: MonthlyClosingEntity): Boolean {
        if (!canNotify(context)) return false
        val (y, m) = c.periodKey.split("-").map { it.toInt() }
        val title = "Fechamento de " + Formats.monthName(m) + " de " + y
        val text = "Resultado: " + Formats.money(c.resultCents) + " · Recebido: " + Formats.money(c.receivedCents)
        val big = buildString {
            appendLine("Receita bruta: " + Formats.money(c.grossCents))
            appendLine("Recebido: " + Formats.money(c.receivedCents) + " · Pendente: " + Formats.money(c.pendingCents))
            appendLine("Combustível: " + Formats.money(c.fuelCents) + " · Pedágios: " + Formats.money(c.tollCents))
            appendLine("Manutenção: " + Formats.money(c.maintenanceCents) + " · Outras: " + Formats.money(c.otherCents))
            appendLine(Formats.km(c.km) + " em " + c.tripCount + " viagens")
            append("Resultado operacional: " + Formats.money(c.resultCents))
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_PERIOD, c.periodKey)
        }
        val pi = PendingIntent.getActivity(
            context, c.periodKey.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, CHANNEL_CLOSING)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.rota_blue_electric))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(c.periodKey.hashCode(), n)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}

/**
 * Roda algumas vezes por dia, 100% offline:
 *  1) gera as despesas recorrentes do mês (sem duplicar);
 *  2) no início de cada mês, grava o fechamento do mês anterior e mostra a notificação.
 * Se o celular estiver desligado no dia 1º, a notificação aparece na próxima execução.
 */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        val repo = Repository.get(applicationContext)
        repo.generateRecurring()
        // Backup periódico na pasta escolhida (só grava se algo mudou).
        AutoBackup.run(applicationContext)
        val pending = repo.ensureClosing()
        if (pending != null && Settings.get(applicationContext).state.value.notifications) {
            if (Notifications.showClosing(applicationContext, pending)) repo.markNotified(pending)
        }
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }

    companion object {
        private const val NAME = "rota_daily"
        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<DailyWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
