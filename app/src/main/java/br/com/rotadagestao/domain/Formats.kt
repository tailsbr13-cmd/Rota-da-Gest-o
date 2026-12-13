package br.com.rotadagestao.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Formatação e leitura de valores no padrão brasileiro (R$ 1.234,56 e DD/MM/AAAA). */
object Formats {

    private val MONTHS = listOf(
        "janeiro", "fevereiro", "março", "abril", "maio", "junho",
        "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"
    )

    fun monthName(month: Int): String = MONTHS[month - 1]

    fun monthTitle(year: Int, month: Int): String =
        monthName(month).replaceFirstChar { it.uppercase() } + " de " + year

    private fun groupThousands(n: Long): String {
        val s = n.toString()
        val sb = StringBuilder()
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append('.')
            sb.append(s[i])
        }
        return sb.toString()
    }

    /** 123456 -> "R$ 1.234,56" ; -500 -> "-R$ 5,00" */
    fun money(cents: Long): String {
        val neg = cents < 0
        val abs = if (neg) -cents else cents
        val reais = abs / 100
        val c = abs % 100
        val body = "R$ " + groupThousands(reais) + "," + c.toString().padStart(2, '0')
        return if (neg) "-$body" else body
    }

    /** Valor sem "R$" para preencher campos de edição: 250000 -> "2.500,00" */
    fun moneyInput(cents: Long): String = money(cents).removePrefix("-").removePrefix("R$ ")

    /** Número com casas decimais no padrão BR: 1234.5 -> "1.234,5" */
    fun decimal(value: Double, maxDecimals: Int = 1): String {
        val bd = BigDecimal.valueOf(value).setScale(maxDecimals, RoundingMode.HALF_UP)
        val neg = bd.signum() < 0
        val abs = bd.abs()
        val intPart = abs.toBigInteger().toLong()
        val frac = abs.subtract(BigDecimal(abs.toBigInteger())).movePointRight(maxDecimals).setScale(0, RoundingMode.HALF_UP).toLong()
        var out = groupThousands(intPart)
        if (maxDecimals > 0 && frac != 0L) {
            out += "," + frac.toString().padStart(maxDecimals, '0').trimEnd('0')
        }
        return if (neg) "-$out" else out
    }

    fun km(value: Double): String = decimal(value, 1) + " km"

    fun date(epochDay: Long): String {
        val d = LocalDate.ofEpochDay(epochDay)
        return d.dayOfMonth.toString().padStart(2, '0') + "/" +
            d.monthValue.toString().padStart(2, '0') + "/" + d.year
    }

    /** "13/12/2026" -> epochDay ; null se inválida */
    fun parseDate(text: String): Long? {
        val p = text.trim().split("/")
        if (p.size != 3) return null
        return try {
            LocalDate.of(p[2].toInt(), p[1].toInt(), p[0].toInt()).toEpochDay()
        } catch (e: Exception) {
            null
        }
    }

    private fun normalizeNumber(raw: String): String? {
        var s = raw.trim().replace("R$", "").replace(" ", "").replace(" ", "")
        if (s.isEmpty()) return null
        if (s.contains(',')) {
            s = s.replace(".", "").replace(',', '.')
        } else if (s.contains('.')) {
            val parts = s.split('.')
            // "1.234" ou "1.234.567" => separador de milhar ; "150.5" => decimal
            val thousands = parts.size > 2 || parts.last().length == 3
            if (thousands) s = s.replace(".", "")
        }
        if (s.count { it == '.' } > 1) return null
        if (!s.all { it.isDigit() || it == '.' || it == '-' }) return null
        return s
    }

    /** Lê valores como "2.500", "2500,50", "R$ 2.500,50", "2500.5". Retorna centavos ou null. Não aceita negativos. */
    fun parseMoney(text: String): Long? {
        val s = normalizeNumber(text) ?: return null
        return try {
            val bd = BigDecimal(s).setScale(2, RoundingMode.HALF_UP)
            if (bd.signum() < 0) null else bd.movePointRight(2).longValueExact()
        } catch (e: Exception) {
            null
        }
    }

    /** Lê números decimais (km, litros). Não aceita negativos. */
    fun parseDecimal(text: String): Double? {
        val s = normalizeNumber(text) ?: return null
        return try {
            val v = BigDecimal(s).toDouble()
            if (v < 0 || v.isNaN() || v.isInfinite()) null else v
        } catch (e: Exception) {
            null
        }
    }

    /** Arredonda um Double para centavos (ex.: litros x preço). */
    fun toCents(reais: Double): Long =
        BigDecimal.valueOf(reais).setScale(2, RoundingMode.HALF_UP).movePointRight(2).toLong()
}
