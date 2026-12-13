package br.com.rotadagestao.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import br.com.rotadagestao.BuildConfig
import br.com.rotadagestao.MainActivity
import br.com.rotadagestao.R
import br.com.rotadagestao.data.Repository
import br.com.rotadagestao.domain.ReleaseInfo
import br.com.rotadagestao.domain.UpdateDecision
import br.com.rotadagestao.domain.UpdatePolicy
import br.com.rotadagestao.work.Notifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest

sealed class CheckState {
    object Idle : CheckState()
    object Checking : CheckState()
    data class Done(val decision: UpdateDecision, val release: ReleaseInfo?) : CheckState()
    data class Error(val message: String) : CheckState()
}

/** Resultado da verificação do banco depois de uma atualização do app. */
data class PostUpdateHealth(val fromVersion: Long, val toVersion: Long, val ok: Boolean, val message: String, val at: Long)

object UpdateManager {
    const val CHANNEL = "atualizacoes"
    const val EXTRA_OPEN_UPDATE = "open_update"
    private const val PREFS = "rota_update"
    private const val NOTIF_AVAILABLE = 5101

    private val _check = MutableStateFlow<CheckState>(CheckState.Idle)
    val check: StateFlow<CheckState> = _check

    private val _health = MutableStateFlow<PostUpdateHealth?>(null)
    val health: StateFlow<PostUpdateHealth?> = _health

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun autoCheckEnabled(ctx: Context) = prefs(ctx).getBoolean("auto", true)
    fun setAutoCheck(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("auto", on).apply()

    fun installedVersionCode(ctx: Context): Long =
        PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Atualizações do app", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Aviso de nova versão e andamento do download"
            }
        )
    }

    // ------------------------------------------------------------------
    // Consulta ao GitHub Releases
    // ------------------------------------------------------------------

    private fun httpGet(url: String, accept: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept", accept)
            c.setRequestProperty("User-Agent", "RotaDaGestao-Android/" + BuildConfig.VERSION_NAME)
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return code to body
        } finally {
            c.disconnect()
        }
    }

    /** Busca a última versão publicada. Atualiza [check]. Nunca lança exceção. */
    suspend fun checkNow(ctx: Context): CheckState = withContext(Dispatchers.IO) {
        if (!BuildConfig.UPDATER_ENABLED) return@withContext CheckState.Error("Nesta versão as atualizações são feitas pela Play Store.").also { _check.value = it }
        _check.value = CheckState.Checking
        val result: CheckState = try {
            val (code, body) = httpGet("https://api.github.com/repos/" + BuildConfig.UPDATE_REPO + "/releases/latest", "application/vnd.github+json")
            when {
                code == 404 -> CheckState.Done(UpdateDecision.UP_TO_DATE, null)
                code == 403 || code == 429 -> CheckState.Error("O GitHub limitou as consultas por enquanto. Tente de novo em alguns minutos.")
                code >= 500 -> CheckState.Error("O GitHub está indisponível no momento (erro $code). Tente mais tarde.")
                code !in 200..299 -> CheckState.Error("Resposta inesperada do GitHub (código $code).")
                else -> {
                    val rel = JSONObject(body)
                    val assets = rel.optJSONArray("assets")
                    var updateJsonUrl: String? = null
                    val assetUrls = HashMap<String, Pair<String, Long>>()
                    if (assets != null) for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val name = a.optString("name")
                        assetUrls[name] = a.optString("browser_download_url") to a.optLong("size")
                        if (name == "update.json") updateJsonUrl = a.optString("browser_download_url")
                    }
                    val url = updateJsonUrl
                    if (url == null) CheckState.Done(UpdateDecision.INVALID, null)
                    else {
                        val (c2, meta) = httpGet(url, "application/json")
                        val info = if (c2 in 200..299) UpdatePolicy.parseUpdateJson(meta) else null
                        val asset = info?.let { assetUrls[it.apkName] }
                        val release = if (info != null && asset != null) info.copy(
                            apkUrl = asset.first,
                            sizeBytes = if (info.sizeBytes > 0) info.sizeBytes else asset.second,
                            publishedAt = info.publishedAt.ifBlank { rel.optString("published_at") },
                            notes = info.notes.ifBlank { rel.optString("body") }
                        ) else null
                        CheckState.Done(UpdatePolicy.decide(installedVersionCode(ctx), release, Build.VERSION.SDK_INT), release)
                    }
                }
            }
        } catch (e: UnknownHostException) {
            CheckState.Error("Sem conexão com a internet. A verificação será feita de novo mais tarde.")
        } catch (e: SocketTimeoutException) {
            CheckState.Error("A conexão está lenta e a consulta passou do tempo limite. Tente novamente.")
        } catch (e: IOException) {
            CheckState.Error("Falha de conexão: " + (e.message ?: "erro de rede"))
        } catch (e: Exception) {
            CheckState.Error("Não foi possível verificar atualizações: " + (e.message ?: "erro desconhecido"))
        }
        prefs(ctx).edit().putLong("lastCheck", System.currentTimeMillis()).apply()
        _check.value = result
        result
    }

    fun lastCheckAt(ctx: Context): Long = prefs(ctx).getLong("lastCheck", 0L)

    /** Notificação "Nova atualização disponível" — uma única vez por versão. */
    fun notifyAvailable(ctx: Context, r: ReleaseInfo) {
        if (prefs(ctx).getLong("notifiedVc", 0L) >= r.versionCode) return
        if (!Notifications.canNotify(ctx)) return // o aviso continua aparecendo dentro do app
        createChannel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 5100,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN_UPDATE, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(ctx, R.color.rota_blue_electric))
            .setContentTitle("Nova atualização disponível!")
            .setContentText("Versão " + r.versionName + " · Existem melhorias e novas funcionalidades disponíveis.")
            .setSubText("ROTA DA GESTÃO")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Versão " + r.versionName + "\nExistem melhorias e novas funcionalidades disponíveis."))
            .setContentIntent(open)
            .addAction(0, "VER ATUALIZAÇÃO", open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIF_AVAILABLE, n)
            prefs(ctx).edit().putLong("notifiedVc", r.versionCode).apply()
        } catch (_: SecurityException) { }
    }

    // ------------------------------------------------------------------
    // Validação do APK baixado
    // ------------------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun certDigests(info: PackageInfo?, includeHistory: Boolean): Set<String> {
        if (info == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val si = info.signingInfo ?: return emptySet()
            if (si.hasMultipleSigners()) si.apkContentsSigners
            else if (includeHistory) si.signingCertificateHistory else arrayOf(si.signingCertificateHistory.last())
        } else info.signatures
        return sigs?.map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }?.toSet() ?: emptySet()
    }

    /**
     * Confere o APK antes de pedir a instalação: mesmo pacote, mesma assinatura do app instalado,
     * versão maior (sem downgrade) e compatível com este Android. Retorna null se estiver tudo certo.
     */
    @Suppress("DEPRECATION")
    fun verifyApk(ctx: Context, file: File, expectedVersionCode: Long): String? {
        val pm = ctx.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: return "O arquivo baixado não é um APK válido."
        if (archive.packageName != ctx.packageName) return "O APK pertence a outro aplicativo (${archive.packageName})."
        val vc = PackageInfoCompat.getLongVersionCode(archive)
        val installed = installedVersionCode(ctx)
        if (vc <= installed) return "O APK é da mesma versão ou mais antigo que o instalado (downgrade bloqueado)."
        if (vc != expectedVersionCode) return "A versão do APK ($vc) não confere com a publicada ($expectedVersionCode)."
        val minSdk = archive.applicationInfo?.minSdkVersion ?: 0
        if (minSdk > Build.VERSION.SDK_INT) return "Este APK exige uma versão mais nova do Android."
        val apkCerts = certDigests(archive, includeHistory = true)
        val mine = certDigests(pm.getPackageInfo(ctx.packageName, flags), includeHistory = false)
        if (apkCerts.isEmpty() || mine.isEmpty()) return "Não foi possível ler a assinatura digital do APK."
        if (!apkCerts.containsAll(mine)) return "A assinatura digital do APK é diferente da do app instalado. Instalação bloqueada por segurança."
        return null
    }

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) { val n = ins.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    // ------------------------------------------------------------------
    // Instalação
    // ------------------------------------------------------------------

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettings(ctx: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))

    /** Abre o instalador oficial do Android para o APK já validado. */
    fun installIntent(ctx: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    // ------------------------------------------------------------------
    // Proteção dos dados antes/depois da atualização
    // ------------------------------------------------------------------

    /** Guarda quantos registros existiam antes de instalar, para comparar depois. */
    suspend fun rememberCountsBeforeUpdate(ctx: Context) {
        val counts = Repository.get(ctx).counts()
        prefs(ctx).edit().putString("countsBefore", counts.entries.joinToString(";") { it.key + "=" + it.value }).apply()
    }

    /**
     * Chamado ao abrir o app. Se a versão mudou desde a última abertura, verifica a integridade do banco
     * e se nenhum registro sumiu.
     */
    suspend fun afterStartup(ctx: Context) = withContext(Dispatchers.IO) {
        val p = prefs(ctx)
        val current = installedVersionCode(ctx)
        val last = p.getLong("lastRunVc", 0L)
        loadHealth(ctx)
        if (last == current) return@withContext
        p.edit().putLong("lastRunVc", current).apply()
        if (last == 0L || last > current) return@withContext // primeira abertura: nada a comparar
        val repo = Repository.get(ctx)
        val problem = runCatching { repo.integrityProblem() }.getOrElse { "não foi possível abrir o banco: ${it.message}" }
        val before = p.getString("countsBefore", null)?.split(';')?.mapNotNull { kv ->
            val parts = kv.split('='); if (parts.size == 2) parts[0] to (parts[1].toIntOrNull() ?: 0) else null
        }?.toMap() ?: emptyMap()
        val now = runCatching { repo.counts() }.getOrDefault(emptyMap())
        val lost = before.filter { (t, n) -> (now[t] ?: 0) < n }.keys
        val ok = problem == null && lost.isEmpty()
        val msg = when {
            problem != null -> "Problema no banco após a atualização ($problem). Restaure o backup de segurança."
            lost.isNotEmpty() -> "Alguns registros não foram encontrados após a atualização (${lost.joinToString()}). Restaure o backup de segurança."
            else -> "Banco de dados conferido após a atualização: tudo certo (" + (now["trips"] ?: 0) + " viagens, " + (now["trucks"] ?: 0) + " caminhões)."
        }
        val h = PostUpdateHealth(last, current, ok, msg, System.currentTimeMillis())
        p.edit().putBoolean("hOk", h.ok).putString("hMsg", h.message).putLong("hFrom", last).putLong("hTo", current).putLong("hAt", h.at)
            .remove("countsBefore").apply()
        _health.value = h
    }

    private fun loadHealth(ctx: Context) {
        val p = prefs(ctx)
        val msg = p.getString("hMsg", null) ?: return
        _health.value = PostUpdateHealth(p.getLong("hFrom", 0), p.getLong("hTo", 0), p.getBoolean("hOk", true), msg, p.getLong("hAt", 0))
    }

    fun dismissHealth(ctx: Context) {
        prefs(ctx).edit().putBoolean("hOk", true).apply()
        _health.value = _health.value?.copy(ok = true)
    }
}
