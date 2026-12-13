package br.com.rotadagestao.domain

import java.security.MessageDigest

/** Dados de uma versão publicada (arquivo update.json anexado a cada release do GitHub). */
data class ReleaseInfo(
    val versionCode: Long,
    val versionName: String,
    val apkName: String,
    val sha256: String,
    val sizeBytes: Long,
    val minSdk: Int,
    val notes: String,
    val publishedAt: String = "",
    val apkUrl: String = ""
)

enum class UpdateDecision(val message: String) {
    AVAILABLE("Nova versão disponível."),
    UP_TO_DATE("Você já está usando a versão mais recente."),
    DOWNGRADE("A versão publicada é mais antiga que a instalada. A atualização foi bloqueada para evitar downgrade."),
    INCOMPATIBLE("Esta atualização exige uma versão mais nova do Android."),
    INVALID("As informações da versão publicada estão incompletas.")
}

object UpdatePolicy {

    fun decide(installedVersionCode: Long, release: ReleaseInfo?, deviceSdk: Int): UpdateDecision {
        if (release == null || release.versionCode <= 0 || release.apkName.isBlank() || release.sha256.length != 64) return UpdateDecision.INVALID
        if (release.versionCode == installedVersionCode) return UpdateDecision.UP_TO_DATE
        if (release.versionCode < installedVersionCode) return UpdateDecision.DOWNGRADE
        if (release.minSdk > deviceSdk) return UpdateDecision.INCOMPATIBLE
        return UpdateDecision.AVAILABLE
    }

    private fun str(json: String, key: String): String? =
        Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(json)?.groupValues?.get(1)
            ?.replace("\\n", "\n")?.replace("\\\"", "\"")?.replace("\\/", "/")?.replace("\\\\", "\\")

    private fun num(json: String, key: String): Long? =
        Regex("\"" + Regex.escape(key) + "\"\\s*:\\s*(-?[0-9]+)").find(json)?.groupValues?.get(1)?.toLongOrNull()

    /** Lê o update.json. Retorna null se faltar algum campo obrigatório. */
    fun parseUpdateJson(json: String): ReleaseInfo? {
        val vc = num(json, "versionCode") ?: return null
        val name = str(json, "versionName") ?: return null
        val apk = str(json, "apk") ?: return null
        val sha = str(json, "sha256")?.lowercase() ?: return null
        val size = num(json, "size") ?: 0L
        val minSdk = num(json, "minSdk")?.toInt() ?: 26
        val notes = str(json, "notes") ?: ""
        val date = str(json, "publishedAt") ?: ""
        return ReleaseInfo(vc, name, apk, sha, size, minSdk, notes, date)
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** "2026-12-13T15:10:00Z" -> "13/12/2026" */
    fun displayDate(iso: String): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(iso) ?: return iso
        val (y, mo, d) = m.destructured
        return "$d/$mo/$y"
    }

    fun displaySize(bytes: Long): String =
        if (bytes <= 0) "—" else Formats.decimal(bytes / 1_048_576.0, 1) + " MB"
}
