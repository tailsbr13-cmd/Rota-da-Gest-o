package br.com.rotadagestao.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import kotlin.random.Random

class SupportTest {
    private val now = LocalDateTime.of(2026, 12, 18, 18, 53)
    private fun ticket(cat: SupportCategory = SupportCategory.PROBLEM, text: String = "O relatório não abre no mês de novembro.") =
        SupportTicket("RG-20261218-1853-K7QF", cat, text, now, "1.4.0", 6, "Motorola moto g · Android 14")

    @Test
    fun assuntoDoEmail() {
        assertEquals("[ROTA DA GESTÃO] - Sugestão de melhoria", Support.subject(SupportCategory.SUGGESTION))
        assertEquals("[ROTA DA GESTÃO] - Relatar problema", Support.subject(SupportCategory.PROBLEM))
    }

    @Test
    fun identificadorUnico() {
        val id = Support.newTicketId(now, Random(1))
        assertTrue(Regex("^RG-20261218-1853-[A-Z2-9]{4}$").matches(id))
        val ids = (1..2000).map { Support.newTicketId(now) }.toSet()
        assertTrue(ids.size > 1990) // praticamente sem repetição no mesmo minuto
        assertNotEquals(Support.newTicketId(now, Random(1)), Support.newTicketId(now, Random(2)))
    }

    @Test
    fun corpoTemTodosOsCampos() {
        val b = Support.body(ticket(), hasImage = true)
        listOf("Aplicativo: Rota da Gestão", "Versão instalada: 1.4.0 (build 6)", "Categoria: Relatar problema",
            "Data e horário do envio: 18/12/2026 às 18:53", "Identificador do chamado: RG-20261218-1853-K7QF",
            "Imagem anexada: sim", "O relatório não abre").forEach { assertTrue(it, b.contains(it)) }
    }

    @Test
    fun validacaoDosCamposObrigatorios() {
        assertEquals(2, Support.validate(null, "   ").size)
        assertEquals(1, Support.validate(SupportCategory.SUGGESTION, "curto").size)
        assertTrue(Support.validate(SupportCategory.SUGGESTION, "Seria ótimo ter gráfico por trimestre!").isEmpty())
        assertEquals(1, Support.validate(SupportCategory.PROBLEM, "x".repeat(8_001)).size)
    }

    @Test
    fun validacaoDaImagem() {
        assertNull(Support.imageProblem("image/jpeg", 2_000_000))
        assertNull(Support.imageProblem("image/png", 500))
        assertTrue(Support.imageProblem("image/gif", 500) != null)
        assertTrue(Support.imageProblem("image/jpeg", 11L * 1024 * 1024) != null)
        assertTrue(Support.imageProblem(null, 500) != null)
    }

    @Test
    fun jsonComAcentosAspasEQuebras() {
        val t = ticket(text = "Linha 1 \"aspas\" ação\nLinha 2 \\ barra 🚚")
        val j = Support.requestJson(t, null, null, null)
        assertTrue(j.contains("\"description\":\"Linha 1 \\\"aspas\\\" ação\\nLinha 2 \\\\ barra 🚚\""))
        assertTrue(j.contains("\"image\":null"))
        assertTrue(j.contains("\"category\":\"PROBLEM\""))
        val withImg = Support.requestJson(t, "print.png", "image/png", "iVBORw0KGgo=")
        assertTrue(withImg.contains("\"image\":{\"name\":\"print.png\",\"mime\":\"image/png\",\"base64\":\"iVBORw0KGgo=\"}"))
    }

    @Test
    fun sucessoSoComConfirmacaoDoServico() {
        val id = "RG-20261218-1853-K7QF"
        assertEquals(SupportOutcome.Delivered(id), Support.parseResponse(200, """{"ok":true,"ticketId":"$id"}""", id))
        assertTrue(Support.parseResponse(200, """{"ok":true,"ticketId":"OUTRO"}""", id) is SupportOutcome.Failed)
        assertTrue(Support.parseResponse(200, "<html>login</html>", id) is SupportOutcome.Failed)
        assertTrue(Support.parseResponse(503, null, id) is SupportOutcome.Failed)
        val f = Support.parseResponse(200, """{"ok":false,"error":"limite de envios atingido"}""", id) as SupportOutcome.Failed
        assertTrue(f.reason.contains("limite"))
    }
}
