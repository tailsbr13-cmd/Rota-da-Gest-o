package br.com.rotadagestao.update

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import br.com.rotadagestao.BuildConfig
import br.com.rotadagestao.R
import br.com.rotadagestao.data.AutoBackup
import br.com.rotadagestao.data.Repository
import br.com.rotadagestao.domain.ReleaseInfo
import br.com.rotadagestao.domain.UpdateDecision
import br.com.rotadagestao.work.Notifications
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Verificação periódica (a cada 12 h, só com internet). Não interfere no uso do app. */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!BuildConfig.UPDATER_ENABLED || !UpdateManager.autoCheckEnabled(applicationContext)) return Result.success()
        val st = UpdateManager.checkNow(applicationContext)
        if (st is CheckState.Done && st.decision == UpdateDecision.AVAILABLE && st.release != null) {
            UpdateManager.notifyAvailable(applicationContext, st.release)
        }
        return Result.success()
    }

    companion object {
        fun schedule(ctx: Context) {
            if (!BuildConfig.UPDATER_ENABLED) return
            val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("rota_update_check", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

/**
 * Baixa o APK em segundo plano:
 *  1. backup de segurança (cópia interna + pasta externa, se configurada) e contagem dos registros;
 *  2. download com progresso real (bytes recebidos ÷ tamanho), cancelável;
 *  3. confere tamanho e SHA-256 (integridade);
 *  4. confere pacote, assinatura digital, versão (sem downgrade) e compatibilidade.
 * Só depois disso a tela oferece "Instalar". Se algo falhar, o arquivo é apagado e nada muda no app.
 */
class UpdateDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val nm = NotificationManagerCompat.from(context)

    private fun notifyProgress(pct: Int, text: String) {
        if (!Notifications.canNotify(applicationContext)) return
        UpdateManager.createChannel(applicationContext)
        val n = NotificationCompat.Builder(applicationContext, UpdateManager.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Baixando atualização do Rota da Gestão")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(pct in 0..99)
            .setProgress(100, pct.coerceIn(0, 100), pct < 0)
            .build()
        try { nm.notify(NOTIF, n) } catch (_: SecurityException) { }
    }

    private suspend fun stage(stage: String, pct: Int = -1, done: Long = 0, total: Long = 0) {
        setProgress(workDataOf(K_STAGE to stage, K_PCT to pct, K_DONE to done, K_TOTAL to total))
    }

    override suspend fun doWork(): Result {
        val url = inputData.getString(K_URL) ?: return fail("Endereço do APK ausente.")
        val sha = inputData.getString(K_SHA)?.lowercase() ?: return fail("Assinatura de integridade ausente.")
        val expectedSize = inputData.getLong(K_SIZE, 0L)
        val vc = inputData.getLong(K_VC, 0L)
        val ctx = applicationContext

        // 1) Proteção dos dados antes de qualquer coisa
        stage("Salvando seus dados e fazendo backup de segurança…")
        try {
            val repo = Repository.get(ctx)
            repo.checkpoint()
            UpdateManager.rememberCountsBeforeUpdate(ctx)
            AutoBackup.safetyCopy(ctx, "antes-da-atualizacao")
            AutoBackup.run(ctx, force = true)
        } catch (e: Exception) {
            return fail("Não foi possível fazer o backup de segurança (${e.message}). A atualização foi interrompida para proteger seus dados.")
        }

        // 2) Download
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val part = File(dir, "RotaDaGestao-$vc.apk.part")
        val apk = File(dir, "RotaDaGestao-$vc.apk")
        val md = MessageDigest.getInstance("SHA-256")
        var conn: HttpURLConnection? = null
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "RotaDaGestao-Android/" + BuildConfig.VERSION_NAME)
            val code = conn.responseCode
            if (code !in 200..299) return fail("O servidor de download respondeu com erro ($code). Tente novamente.")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: expectedSize
            var done = 0L
            var lastPct = -1
            conn.inputStream.use { ins ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (isStopped) { part.delete(); return Result.failure(workDataOf(K_ERROR to "Download cancelado.")) }
                        val n = ins.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        val pct = if (total > 0) (done * 100 / total).toInt() else -1
                        if (pct != lastPct) {
                            lastPct = pct
                            stage("Baixando…", pct, done, total)
                            notifyProgress(pct, if (pct >= 0) "$pct%" else "Baixando…")
                        }
                    }
                }
            }
            // 3) Integridade
            stage("Verificando integridade do arquivo…", 100, done, total)
            if (expectedSize > 0 && done != expectedSize) { part.delete(); return fail("O download veio incompleto ($done de $expectedSize bytes). Tente novamente.") }
            val got = md.digest().joinToString("") { "%02x".format(it) }
            if (got != sha) { part.delete(); return fail("O arquivo baixado está corrompido (SHA-256 não confere). Nada foi instalado.") }
            if (!part.renameTo(apk)) { part.delete(); return fail("Não foi possível preparar o arquivo baixado.") }
        } catch (e: UnknownHostException) {
            part.delete(); return fail("Sem conexão com a internet durante o download.")
        } catch (e: SocketTimeoutException) {
            part.delete(); return fail("A conexão ficou lenta demais e o download passou do tempo limite. Tente novamente.")
        } catch (e: IOException) {
            part.delete(); return fail("O download foi interrompido (${e.message ?: "falha de rede"}). Tente novamente.")
        } finally {
            conn?.disconnect()
        }

        // 4) Assinatura e versão
        stage("Validando assinatura digital…", 100)
        val problem = UpdateManager.verifyApk(ctx, apk, vc)
        if (problem != null) { apk.delete(); return fail(problem) }

        nm.cancel(NOTIF)
        return Result.success(workDataOf(K_PATH to apk.absolutePath))
    }

    private fun fail(msg: String): Result {
        nm.cancel(NOTIF)
        return Result.failure(workDataOf(K_ERROR to msg))
    }

    companion object {
        const val NAME = "rota_update_download"
        private const val NOTIF = 5102
        const val K_URL = "url"; const val K_SHA = "sha"; const val K_SIZE = "size"; const val K_VC = "vc"
        const val K_STAGE = "stage"; const val K_PCT = "pct"; const val K_DONE = "done"; const val K_TOTAL = "total"
        const val K_PATH = "path"; const val K_ERROR = "error"

        fun start(ctx: Context, r: ReleaseInfo) {
            val req = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
                .setInputData(workDataOf(K_URL to r.apkUrl, K_SHA to r.sha256, K_SIZE to r.sizeBytes, K_VC to r.versionCode))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE, req)
        }

        fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork(NAME)
    }
}
