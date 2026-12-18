package br.com.rotadagestao.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import br.com.rotadagestao.BuildConfig
import br.com.rotadagestao.domain.Support
import br.com.rotadagestao.domain.SupportCategory
import br.com.rotadagestao.domain.SupportOutcome
import br.com.rotadagestao.domain.SupportTicket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.LocalDateTime
import java.util.Base64

/** Imagem pronta para envio (já validada e, se necessário, reduzida). */
data class SupportImage(val bytes: ByteArray, val mime: String, val name: String)

enum class TicketStatus(val label: String) {
    DELIVERED("Enviado"),
    EMAIL_APP("Aberto no app de e-mail"),
    FAILED("Não enviado")
}

data class TicketRecord(
    val id: String,
    val category: SupportCategory,
    val description: String,
    val createdAt: String,
    val status: TicketStatus,
    val error: String? = null,
    val imagePath: String? = null
)

/**
 * Central de Suporte.
 *
 * Envio integrado: POST para o serviço do Google Apps Script da conta do dono do app
 * (endereço em BuildConfig.SUPPORT_URL). Nenhuma senha ou token fica no aplicativo.
 * Só é considerado enviado quando o serviço confirma o recebimento.
 *
 * Sem o serviço configurado, usa a alternativa: abre o app de e-mail com destinatário,
 * assunto, texto e imagem já preenchidos. Nesse caso o app NÃO afirma que foi enviado.
 */
object SupportService {
    private const val PREFS = "rota_support"

    val integrated: Boolean get() = BuildConfig.SUPPORT_URL.isNotBlank()

    private val _history = MutableStateFlow<List<TicketRecord>>(emptyList())
    val history: StateFlow<List<TicketRecord>> = _history

    fun device(): String = (Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE).trim()

    fun newTicket(category: SupportCategory, description: String): SupportTicket = SupportTicket(
        id = Support.newTicketId(), category = category, description = description.trim(), createdAt = LocalDateTime.now(),
        appVersion = BuildConfig.VERSION_NAME, versionCode = BuildConfig.VERSION_CODE.toLong(), device = device()
    )

    // ------------------------------------------------------------------ imagem

    /** Lê a imagem da galeria, valida formato/tamanho e reduz fotos grandes (máx. 1920 px, JPEG 85%). */
    suspend fun prepareImage(ctx: Context, uri: Uri): Result<SupportImage> = withContext(Dispatchers.IO) {
        runCatching {
            val cr = ctx.contentResolver
            var mime = cr.getType(uri)?.lowercase()
            var name = "imagem"
            var size = -1L
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
            if (mime == null) {
                val n = name.lowercase()
                mime = when { n.endsWith(".png") -> "image/png"; n.endsWith(".jpg") || n.endsWith(".jpeg") -> "image/jpeg"; else -> null }
            }
            val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Não foi possível abrir a imagem.")
            if (size <= 0) size = bytes.size.toLong()
            Support.imageProblem(mime, size)?.let { throw IllegalArgumentException(it) }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalArgumentException("O arquivo escolhido não é uma imagem válida.")
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            if (bytes.size <= 2_500_000 && maxSide <= 2560) {
                SupportImage(bytes, if (mime == "image/png") "image/png" else "image/jpeg", name)
            } else {
                var sample = 1
                while (maxSide / (sample * 2) >= 1920) sample *= 2
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: throw IllegalArgumentException("Não foi possível ler a imagem.")
                val scale = 1920f / maxOf(bmp.width, bmp.height)
                val finalBmp = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
                val out = ByteArrayOutputStream()
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                SupportImage(out.toByteArray(), "image/jpeg", name.substringBeforeLast('.') + ".jpg")
            }
        }
    }

    private fun imageFile(ctx: Context, id: String, mime: String): File {
        val dir = File(ctx.filesDir, "support").apply { mkdirs() }
        return File(dir, id + if (mime == "image/png") ".png" else ".jpg")
    }

    // ------------------------------------------------------------------ envio integrado

    /** Envia ao serviço e só devolve Delivered com a confirmação dele. Nunca lança exceção. */
    suspend fun send(ctx: Context, t: SupportTicket, image: SupportImage?): SupportOutcome = withContext(Dispatchers.IO) {
        if (!integrated) return@withContext SupportOutcome.Failed("Envio integrado ainda não configurado.", retryable = false)
        if (!RouteService.isOnline(ctx)) return@withContext SupportOutcome.Failed(
            "Sem conexão com a internet. O chamado ficou salvo e pode ser enviado quando houver sinal.")
        val json = Support.requestJson(t, image?.name, image?.mime, image?.let { Base64.getEncoder().encodeToString(it.bytes) })
        try {
            var url = URL(BuildConfig.SUPPORT_URL)
            var conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 15_000
            conn.readTimeout = 45_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            var code = conn.responseCode
            // O Apps Script responde com redirecionamento para buscar o resultado (GET).
            var hops = 0
            while (code in 300..399 && hops < 5) {
                val loc = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                url = URL(url, loc)
                conn = url.openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 15_000
                conn.readTimeout = 45_000
                code = conn.responseCode
                hops++
            }
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }
            conn.disconnect()
            Support.parseResponse(code, body, t.id)
        } catch (e: UnknownHostException) {
            SupportOutcome.Failed("Sem conexão com a internet. O chamado ficou salvo e pode ser enviado quando houver sinal.")
        } catch (e: SocketTimeoutException) {
            SupportOutcome.Failed("A conexão está lenta e o envio passou do tempo limite. Tente novamente.")
        } catch (e: IOException) {
            SupportOutcome.Failed("Falha de conexão durante o envio (${e.message ?: "erro de rede"}). Tente novamente.")
        } catch (e: Exception) {
            SupportOutcome.Failed("Erro inesperado no envio: ${e.message ?: ""}")
        }
    }

    // ------------------------------------------------------------------ alternativa: app de e-mail

    /** Intent do app de e-mail com tudo preenchido (inclusive a imagem). */
    fun emailIntent(ctx: Context, t: SupportTicket, image: SupportImage?): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(Support.EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, Support.subject(t.category))
            putExtra(Intent.EXTRA_TEXT, Support.body(t, image != null))
            if (image != null) {
                val f = imageFile(ctx, t.id, image.mime).apply { writeBytes(image.bytes) }
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                putExtra(Intent.EXTRA_STREAM, uri)
                type = image.mime
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else type = "text/plain"
            // Mostra só apps de e-mail, mantendo o anexo.
            selector = Intent(Intent.ACTION_SENDTO).setData(Uri.parse("mailto:"))
        }
        return Intent.createChooser(send, "Enviar chamado pelo e-mail").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    // ------------------------------------------------------------------ histórico local

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        val arr = runCatching { JSONArray(prefs(ctx).getString("tickets", "[]")) }.getOrElse { JSONArray() }
        _history.value = (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                TicketRecord(
                    o.getString("id"), SupportCategory.valueOf(o.getString("category")), o.getString("description"),
                    o.getString("createdAt"), TicketStatus.valueOf(o.getString("status")),
                    if (o.isNull("error")) null else o.optString("error"), if (o.isNull("image")) null else o.optString("image")
                )
            }.getOrNull()
        }
    }

    private fun save(ctx: Context, list: List<TicketRecord>) {
        val arr = JSONArray()
        list.take(30).forEach { r ->
            arr.put(JSONObject().put("id", r.id).put("category", r.category.name).put("description", r.description)
                .put("createdAt", r.createdAt).put("status", r.status.name)
                .put("error", r.error ?: JSONObject.NULL).put("image", r.imagePath ?: JSONObject.NULL))
        }
        prefs(ctx).edit().putString("tickets", arr.toString()).apply()
        _history.value = list.take(30)
    }

    /** Registra o resultado. Chamados não enviados guardam texto e imagem para tentar de novo. */
    fun record(ctx: Context, t: SupportTicket, image: SupportImage?, status: TicketStatus, error: String? = null) {
        val keepImage = status == TicketStatus.FAILED && image != null
        val path = if (keepImage) imageFile(ctx, t.id, image!!.mime).apply { writeBytes(image.bytes) }.absolutePath else null
        if (status == TicketStatus.DELIVERED) File(ctx.filesDir, "support").listFiles()?.filter { it.name.startsWith(t.id) }?.forEach { it.delete() }
        val rec = TicketRecord(t.id, t.category, t.description, Support.dateTime(t.createdAt), status, error, path)
        save(ctx, listOf(rec) + _history.value.filter { it.id != t.id })
    }

    /** Reconstrói um chamado salvo (mesmo identificador) para nova tentativa. */
    fun restore(r: TicketRecord): Pair<SupportTicket, SupportImage?> {
        val t = SupportTicket(r.id, r.category, r.description, LocalDateTime.now(), BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE.toLong(), device())
        val img = r.imagePath?.let { File(it) }?.takeIf { it.exists() }?.let {
            SupportImage(it.readBytes(), if (it.name.endsWith(".png")) "image/png" else "image/jpeg", it.name)
        }
        return t to img
    }
}
