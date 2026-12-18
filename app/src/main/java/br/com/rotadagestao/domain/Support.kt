package br.com.rotadagestao.domain

import java.time.LocalDateTime
import kotlin.random.Random

enum class SupportCategory(val label: String) {
    SUGGESTION("Sugestão de melhoria"),
    PROBLEM("Relatar problema")
}

/** Dados de um chamado (sem a imagem, que vai separada). */
data class SupportTicket(
    val id: String,
    val category: SupportCategory,
    val description: String,
    val createdAt: LocalDateTime,
    val appVersion: String,
    val versionCode: Long,
    val device: String
)

sealed class SupportOutcome {
    /** O serviço CONFIRMOU o recebimento. Só aqui o app mostra "Chamado enviado com sucesso!". */
    data class Delivered(val ticketId: String) : SupportOutcome()
    data class Failed(val reason: String, val retryable: Boolean = true) : SupportOutcome()
}

object Support {
    const val EMAIL = "jadentailsbr@gmail.com"
    const val APP_NAME = "Rota da Gestão"
    const val MAX_DESCRIPTION = 8_000
    const val MIN_DESCRIPTION = 10
    /** Tamanho máximo da imagem escolhida na galeria. */
    const val MAX_IMAGE_BYTES = 10L * 1024 * 1024
    val IMAGE_TYPES = setOf("image/jpeg", "image/jpg", "image/png")

    private const val ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // sem 0/O, 1/I para não confundir

    /** "RG-20261218-1853-K7QF": data/hora + 4 caracteres aleatórios (≈1 milhão de combinações por minuto). */
    fun newTicketId(now: LocalDateTime = LocalDateTime.now(), random: Random = Random.Default): String {
        val d = "%04d%02d%02d".format(now.year, now.monthValue, now.dayOfMonth)
        val t = "%02d%02d".format(now.hour, now.minute)
        val suffix = (1..4).map { ID_CHARS[random.nextInt(ID_CHARS.length)] }.joinToString("")
        return "RG-$d-$t-$suffix"
    }

    fun subject(c: SupportCategory) = "[ROTA DA GESTÃO] - " + c.label

    fun dateTime(t: LocalDateTime): String =
        "%02d/%02d/%04d às %02d:%02d".format(t.dayOfMonth, t.monthValue, t.year, t.hour, t.minute)

    /** Corpo do e-mail (texto simples). */
    fun body(t: SupportTicket, hasImage: Boolean): String = buildString {
        appendLine("Aplicativo: $APP_NAME")
        appendLine("Versão instalada: ${t.appVersion} (build ${t.versionCode})")
        appendLine("Categoria: ${t.category.label}")
        appendLine("Data e horário do envio: ${dateTime(t.createdAt)}")
        appendLine("Identificador do chamado: ${t.id}")
        appendLine("Aparelho: ${t.device}")
        appendLine("Imagem anexada: ${if (hasImage) "sim" else "não"}")
        appendLine()
        appendLine("Descrição:")
        append(t.description.trim())
    }

    /** Erros de preenchimento (vazio = pode enviar). */
    fun validate(category: SupportCategory?, description: String): List<String> {
        val errors = mutableListOf<String>()
        if (category == null) errors += "Escolha o assunto: sugestão de melhoria ou relatar problema."
        val text = description.trim()
        when {
            text.isEmpty() -> errors += "Descreva sua sugestão ou o problema encontrado."
            text.length < MIN_DESCRIPTION -> errors += "Escreva um pouco mais (pelo menos $MIN_DESCRIPTION caracteres)."
            text.length > MAX_DESCRIPTION -> errors += "Texto muito longo (máximo de $MAX_DESCRIPTION caracteres)."
        }
        return errors
    }

    /** Valida a imagem escolhida. null = aceita. */
    fun imageProblem(mime: String?, sizeBytes: Long): String? = when {
        mime == null || mime.lowercase() !in IMAGE_TYPES -> "Formato não aceito. Escolha uma imagem JPG, JPEG ou PNG."
        sizeBytes <= 0 -> "Não foi possível ler a imagem escolhida."
        sizeBytes > MAX_IMAGE_BYTES -> "Imagem muito grande (máximo de 10 MB)."
        else -> null
    }

    fun jsonString(s: String): String {
        val sb = StringBuilder("\"")
        for (ch in s) when {
            ch == '"' -> sb.append("\\\"")
            ch == '\\' -> sb.append("\\\\")
            ch == '\n' -> sb.append("\\n")
            ch == '\r' -> sb.append("\\r")
            ch == '\t' -> sb.append("\\t")
            ch < ' ' -> sb.append("\\u%04x".format(ch.code))
            else -> sb.append(ch) // acentos e emojis seguem como UTF-8
        }
        return sb.append('"').toString()
    }

    /**
     * Pacote enviado ao serviço de envio (Google Apps Script da conta do dono do app).
     * O destinatário e o assunto NÃO são escolhidos pelo app: o serviço usa valores fixos,
     * então ninguém consegue usá-lo para mandar e-mail a outras pessoas.
     */
    fun requestJson(t: SupportTicket, imageName: String?, imageMime: String?, imageBase64: String?): String = buildString {
        append('{')
        append("\"v\":1,")
        append("\"ticketId\":").append(jsonString(t.id)).append(',')
        append("\"category\":").append(jsonString(t.category.name)).append(',')
        append("\"description\":").append(jsonString(t.description.trim())).append(',')
        append("\"appVersion\":").append(jsonString(t.appVersion)).append(',')
        append("\"versionCode\":").append(t.versionCode).append(',')
        append("\"createdAt\":").append(jsonString(dateTime(t.createdAt))).append(',')
        append("\"device\":").append(jsonString(t.device)).append(',')
        if (imageBase64 != null && imageMime != null) {
            append("\"image\":{\"name\":").append(jsonString(imageName ?: "imagem")).append(",\"mime\":").append(jsonString(imageMime))
                .append(",\"base64\":").append(jsonString(imageBase64)).append('}')
        } else append("\"image\":null")
        append('}')
    }

    /** Só considera entregue se o serviço responder ok:true com o MESMO identificador. */
    fun parseResponse(httpCode: Int, body: String?, ticketId: String): SupportOutcome {
        if (httpCode == 429) return SupportOutcome.Failed("Muitos chamados em pouco tempo. Aguarde alguns minutos e tente novamente.")
        if (httpCode >= 500) return SupportOutcome.Failed("O serviço de envio está indisponível no momento (erro $httpCode).")
        if (httpCode !in 200..299 || body == null) return SupportOutcome.Failed("O serviço de envio não respondeu corretamente (código $httpCode).")
        val ok = Regex("\"ok\"\\s*:\\s*true").containsMatchIn(body)
        val id = Regex("\"ticketId\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
        if (ok && id == ticketId) return SupportOutcome.Delivered(ticketId)
        val err = Regex("\"error\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
        return if (err != null) SupportOutcome.Failed("O serviço recusou o chamado: $err", retryable = !err.contains("inválid"))
        else SupportOutcome.Failed("Não foi possível confirmar o recebimento do chamado.")
    }
}
