package br.com.rotadagestao.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import br.com.rotadagestao.R
import br.com.rotadagestao.domain.FinancialSummary
import br.com.rotadagestao.domain.Formats
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.YearMonth

data class PdfReport(
    val title: String,
    val truckLabel: String,
    val truckDetails: String?,
    val periodLabel: String,
    val summary: FinancialSummary,
    val monthly: List<Pair<YearMonth, FinancialSummary>>,
    val note: String? = null
)

/** Gera o relatório em PDF (A4) sem internet e compartilha pelos apps instalados. */
object PdfExporter {
    private const val W = 595
    private const val H = 842
    private const val M = 40f

    private val navy = Color.rgb(2, 19, 51)
    private val electric = Color.rgb(30, 155, 255)
    private val green = Color.rgb(22, 146, 74)
    private val red = Color.rgb(211, 47, 47)
    private val gray = Color.rgb(90, 104, 128)
    private val light = Color.rgb(235, 240, 247)

    fun create(context: Context, r: PdfReport): File {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, 1).create())
        val c = page.canvas
        draw(context, c, r)
        doc.finishPage(page)

        val dir = File(context.cacheDir, "relatorios").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val safe = r.periodLabel.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-')
        val file = File(dir, "Rota-da-Gestao-$safe.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Relatório Rota da Gestão")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Compartilhar relatório").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun paint(size: Float, color: Int = navy, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }

    private fun draw(context: Context, c: Canvas, r: PdfReport) {
        val s = r.summary
        // Cabeçalho
        val header = Paint().apply { color = navy }
        c.drawRect(0f, 0f, W.toFloat(), 110f, header)
        val logo: Bitmap? = BitmapFactory.decodeResource(context.resources, R.drawable.logo_rota_gestao)
        if (logo != null) c.drawBitmap(logo, null, RectF(M, 18f, M + 74f, 92f), Paint(Paint.FILTER_BITMAP_FLAG))
        c.drawText("ROTA DA GESTÃO", M + 90f, 48f, paint(20f, Color.WHITE, true))
        c.drawText(r.title, M + 90f, 70f, paint(12f, Color.rgb(185, 201, 227)))
        c.drawText("Gerado em " + Formats.date(java.time.LocalDate.now().toEpochDay()) + " " +
            LocalDateTime.now().toLocalTime().toString().take(5), M + 90f, 88f, paint(9f, Color.rgb(185, 201, 227)))

        var y = 140f
        c.drawText("Caminhão: " + r.truckLabel, M, y, paint(12f, navy, true)); y += 16f
        if (r.truckDetails != null) { c.drawText(r.truckDetails, M, y, paint(10f, gray)); y += 14f }
        c.drawText("Período: " + r.periodLabel, M, y, paint(12f, navy, true)); y += 24f

        // Resultado destacado
        val box = Paint().apply { color = light }
        c.drawRoundRect(RectF(M, y, W - M, y + 64f), 10f, 10f, box)
        c.drawText("Resultado operacional (recebido − custos)", M + 14f, y + 22f, paint(10f, gray))
        c.drawText(Formats.money(s.cashResultCents), M + 14f, y + 50f, paint(22f, if (s.cashResultCents >= 0) green else red, true))
        c.drawText("Com fretes contratados", W / 2f + 20f, y + 22f, paint(10f, gray))
        c.drawText(Formats.money(s.contractedResultCents), W / 2f + 20f, y + 50f, paint(16f, if (s.contractedResultCents >= 0) green else red, true))
        y += 86f

        fun row(label: String, value: String, color: Int = navy, bold: Boolean = false) {
            c.drawText(label, M, y, paint(11f, gray))
            val p = paint(11f, color, bold)
            c.drawText(value, W / 2f - 10f - p.measureText(value), y, p)
            y += 18f
        }

        val colTop = y
        c.drawText("RECEITAS", M, y, paint(10f, electric, true)); y += 18f
        row("Receita bruta (contratada)", Formats.money(s.grossCents))
        row("Recebido no período", Formats.money(s.receivedCents), green)
        row("Pendente", Formats.money(s.pendingCents), Color.rgb(178, 106, 0))
        y += 8f
        c.drawText("OPERAÇÃO", M, y, paint(10f, electric, true)); y += 18f
        row("Viagens", s.tripCount.toString())
        row("Quilometragem", Formats.km(s.km))
        row("Km carregado / vazio", Formats.decimal(s.loadedKm) + " / " + Formats.decimal(s.emptyKm))
        row("Frete por km", s.revenuePerKmCents?.let { Formats.money(it) } ?: "—")
        row("Litros abastecidos", Formats.decimal(s.liters, 1) + " L")
        row("Média de consumo", s.avgKmPerLiter?.let { Formats.decimal(it, 2) + " km/L" } ?: "dados insuficientes")
        val leftEnd = y

        // Coluna direita: despesas
        y = colTop
        val x2 = W / 2f + 20f
        fun row2(label: String, value: String, color: Int = red, bold: Boolean = false) {
            c.drawText(label, x2, y, paint(11f, gray))
            val p = paint(11f, color, bold)
            c.drawText(value, W - M - p.measureText(value), y, p)
            y += 18f
        }
        c.drawText("DESPESAS", x2, y, paint(10f, electric, true)); y += 18f
        row2("Combustível", Formats.money(s.fuelCents))
        row2("Pedágios", Formats.money(s.tollCents))
        row2("Alimentação e hospedagem", Formats.money(s.otherDirectCents))
        row2("Manutenção", Formats.money(s.maintenanceCents))
        row2("Outras operacionais", Formats.money(s.otherOperationalCents))
        row2("Total de custos", Formats.money(s.totalCostsCents), red, true)
        row2("Custo por km", s.costPerKmCents?.let { Formats.money(it) } ?: "—", navy)
        if (s.personalCents > 0) row2("Pessoais (fora do custo)", Formats.money(s.personalCents), gray)

        y = maxOf(leftEnd, y) + 20f

        // Gráfico 1: receitas x despesas por mês
        if (r.monthly.isNotEmpty()) {
            c.drawText("EVOLUÇÃO MENSAL — RECEBIDO x CUSTOS", M, y, paint(10f, electric, true)); y += 12f
            val chartH = 150f
            val top = y
            val maxV = (r.monthly.flatMap { listOf(it.second.receivedCents, it.second.totalCostsCents) }.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
            val n = r.monthly.size
            val slot = (W - 2 * M) / n
            val bw = slot * 0.3f
            val axis = Paint().apply { color = Color.rgb(200, 210, 225); strokeWidth = 1f }
            c.drawLine(M, top + chartH, W - M, top + chartH, axis)
            val pg = Paint().apply { color = green }
            val pr = Paint().apply { color = red }
            r.monthly.forEachIndexed { i, (ym, sum) ->
                val x = M + i * slot + slot * 0.18f
                val h1 = sum.receivedCents / maxV * chartH
                val h2 = sum.totalCostsCents / maxV * chartH
                c.drawRect(x, top + chartH - h1, x + bw, top + chartH, pg)
                c.drawRect(x + bw + 3f, top + chartH - h2, x + 2 * bw + 3f, top + chartH, pr)
                val label = Formats.monthName(ym.monthValue).take(3) + "/" + (ym.year % 100).toString().padStart(2, '0')
                c.drawText(label, x, top + chartH + 14f, paint(8f, gray))
            }
            y = top + chartH + 30f
            c.drawRect(M, y - 8f, M + 8f, y, pg); c.drawText("Recebido", M + 12f, y, paint(9f, gray))
            c.drawRect(M + 80f, y - 8f, M + 88f, y, pr); c.drawText("Custos", M + 92f, y, paint(9f, gray))
            y += 22f
        }

        // Gráfico 2: distribuição das despesas
        val groups = s.byGroup().filter { it.value > 0 }
        if (groups.isNotEmpty() && y < H - 120f) {
            c.drawText("DISTRIBUIÇÃO DAS DESPESAS", M, y, paint(10f, electric, true)); y += 10f
            val total = groups.values.sum().toFloat()
            val colors = intArrayOf(electric, Color.rgb(255, 181, 71), red, Color.rgb(155, 124, 255), gray)
            var x = M
            val barW = W - 2 * M
            groups.entries.forEachIndexed { i, e ->
                val w = e.value / total * barW
                c.drawRect(x, y, x + w, y + 16f, Paint().apply { color = colors[i % colors.size] })
                x += w
            }
            y += 30f
            groups.entries.forEachIndexed { i, e ->
                c.drawRect(M, y - 8f, M + 8f, y, Paint().apply { color = colors[i % colors.size] })
                c.drawText(e.key.label + ": " + Formats.money(e.value) + " (" + Formats.decimal(e.value / total * 100.0, 0) + "%)", M + 12f, y, paint(9f, gray))
                y += 14f
            }
        }

        if (r.note != null) c.drawText(r.note, M, H - 52f, paint(9f, red, true))
        c.drawText("Valores calculados a partir dos registros salvos no aparelho. Resultado operacional considera somente o dinheiro efetivamente recebido.",
            M, H - 34f, paint(7.5f, gray))
        c.drawText("Rota da Gestão — Sua estrada, suas conquistas.", M, H - 22f, paint(8f, gray, true))
    }
}
