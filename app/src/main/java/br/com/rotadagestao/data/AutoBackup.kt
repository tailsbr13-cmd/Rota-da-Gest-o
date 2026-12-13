package br.com.rotadagestao.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class AutoBackupState(
    val folderUri: String? = null,
    val folderName: String? = null,
    val enabled: Boolean = false,
    val lastAt: Long = 0L,
    val lastMessage: String? = null,
    val lastOk: Boolean = true
)

data class BackupFile(val name: String, val uri: Uri, val lastModified: Long, val size: Long)

/**
 * Backup automático em uma pasta escolhida pelo usuário (fora da área privada do app,
 * que o Android apaga ao desinstalar).
 *
 *  - Um arquivo por dia: RotaDaGestao-backup-AAAA-MM-DD.json (mantém os 15 mais recentes).
 *  - Roda após cada alteração (com 1 minuto de espera, para juntar várias alterações),
 *    na rotina periódica do app e antes de cada atualização.
 *  - Não regrava se nada mudou desde o último backup.
 *  - Sempre guarda também uma cópia de segurança interna (protege em atualizações).
 */
object AutoBackup {
    private const val PREFS = "rota_autobackup"
    private const val PREFIX = "RotaDaGestao-backup-"
    private const val KEEP = 15
    private val mutex = Mutex()

    private val _state = MutableStateFlow(AutoBackupState())
    val state: StateFlow<AutoBackupState> = _state

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun refresh(ctx: Context) {
        val p = prefs(ctx)
        val uri = p.getString("folder", null)
        val name = uri?.let { runCatching { DocumentFile.fromTreeUri(ctx, Uri.parse(it))?.name }.getOrNull() }
        _state.value = AutoBackupState(
            folderUri = uri,
            folderName = name,
            enabled = p.getBoolean("enabled", false) && uri != null && hasAccess(ctx, Uri.parse(uri)),
            lastAt = p.getLong("lastAt", 0L),
            lastMessage = p.getString("lastMessage", null),
            lastOk = p.getBoolean("lastOk", true)
        )
    }

    fun hasAccess(ctx: Context, uri: Uri): Boolean =
        ctx.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission && it.isReadPermission }

    /** Guarda a pasta escolhida no seletor do Android, com permissão permanente. */
    fun setFolder(ctx: Context, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, flags) }
        // libera a pasta antiga, se houver
        prefs(ctx).getString("folder", null)?.let { old ->
            if (old != uri.toString()) runCatching { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        prefs(ctx).edit().putString("folder", uri.toString()).putBoolean("enabled", true).remove("lastHash").apply()
        refresh(ctx)
    }

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("enabled", on).apply()
        refresh(ctx)
    }

    private fun folder(ctx: Context): DocumentFile? {
        val uri = prefs(ctx).getString("folder", null)?.let { Uri.parse(it) } ?: return null
        if (!hasAccess(ctx, uri)) return null
        return DocumentFile.fromTreeUri(ctx, uri)?.takeIf { it.exists() && it.canWrite() }
    }

    private fun record(ctx: Context, ok: Boolean, msg: String, hash: String? = null) {
        prefs(ctx).edit().apply {
            putBoolean("lastOk", ok)
            putString("lastMessage", msg)
            if (ok) putLong("lastAt", System.currentTimeMillis())
            if (hash != null) putString("lastHash", hash)
        }.apply()
        refresh(ctx)
    }

    private fun payloadHash(json: String): String? = Regex("\"sha256\"\\s*:\\s*\"([0-9a-f]{64})\"").find(json)?.groupValues?.get(1)

    /** Cópia de segurança interna (sobrevive a atualizações do app). */
    suspend fun safetyCopy(ctx: Context, label: String): File = withContext(Dispatchers.IO) {
        val json = Backup.export(Repository.get(ctx).snapshot(), Settings.get(ctx).toMap())
        val dir = File(ctx.filesDir, "backups-seguranca").apply { mkdirs() }
        val f = File(dir, "$label.json")
        f.writeText(json, Charsets.UTF_8)
        f
    }

    /**
     * Faz o backup na pasta escolhida.
     * @param force grava mesmo sem alterações (botão "Fazer backup agora").
     * @return mensagem do resultado.
     */
    suspend fun run(ctx: Context, force: Boolean = false): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            val p = prefs(ctx)
            if (!force && !p.getBoolean("enabled", false)) return@withLock "Backup automático desativado."
            val dir = folder(ctx)
            if (dir == null) {
                val msg = "Sem acesso à pasta de backup. Escolha a pasta novamente em Ajustes › Backup."
                if (p.getString("folder", null) != null) record(ctx, false, msg)
                return@withLock msg
            }
            try {
                val json = Backup.export(Repository.get(ctx).snapshot(), Settings.get(ctx).toMap())
                val hash = payloadHash(json)
                if (!force && hash != null && hash == p.getString("lastHash", null)) return@withLock "Nada mudou desde o último backup."
                val name = PREFIX + LocalDate.now().toString()
                val file = dir.findFile("$name.json") ?: dir.createFile("application/json", name)
                    ?: throw IllegalStateException("não foi possível criar o arquivo na pasta")
                ctx.contentResolver.openOutputStream(file.uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    ?: throw IllegalStateException("não foi possível gravar o arquivo")
                // mantém só os mais recentes
                dir.listFiles().filter { (it.name ?: "").startsWith(PREFIX) }.sortedByDescending { it.name }.drop(KEEP)
                    .forEach { runCatching { it.delete() } }
                val msg = "Backup salvo em " + (dir.name ?: "pasta escolhida") + " (" + file.name + ")."
                record(ctx, true, msg, hash)
                msg
            } catch (e: Exception) {
                val msg = "Falha no backup automático: " + (e.message ?: "erro desconhecido")
                record(ctx, false, msg)
                msg
            }
        }
    }

    /** Backups encontrados na pasta escolhida (mais recente primeiro). */
    suspend fun list(ctx: Context): List<BackupFile> = withContext(Dispatchers.IO) {
        val dir = folder(ctx) ?: return@withContext emptyList()
        dir.listFiles()
            .filter { it.isFile && (it.name ?: "").endsWith(".json") }
            .map { BackupFile(it.name ?: "", it.uri, it.lastModified(), it.length()) }
            .sortedWith(compareByDescending<BackupFile> { it.name.startsWith(PREFIX) }.thenByDescending { it.name }.thenByDescending { it.lastModified })
    }

    /** Lista os backups .json de uma pasta escolhida agora (por exemplo, depois de reinstalar). */
    suspend fun listIn(ctx: Context, treeUri: Uri): List<BackupFile> = withContext(Dispatchers.IO) {
        val dir = DocumentFile.fromTreeUri(ctx, treeUri) ?: return@withContext emptyList()
        dir.listFiles()
            .filter { it.isFile && (it.name ?: "").endsWith(".json") }
            .map { BackupFile(it.name ?: "", it.uri, it.lastModified(), it.length()) }
            .sortedByDescending { it.name }
    }

    /** Agenda um backup 1 minuto após a última alteração (várias alterações seguidas viram um só backup). */
    fun scheduleAfterChange(ctx: Context) {
        if (!prefs(ctx).getBoolean("enabled", false)) return
        val req = OneTimeWorkRequestBuilder<AutoBackupWorker>().setInitialDelay(1, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("rota_auto_backup", ExistingWorkPolicy.REPLACE, req)
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        AutoBackup.run(applicationContext)
        return Result.success()
    }
}
