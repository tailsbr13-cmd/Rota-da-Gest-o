package br.com.rotadagestao.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CitySearchTest {

    /** Usa a base real embutida no app (app/src/main/assets/municipios.csv). */
    private val cities: List<City> by lazy {
        val f = listOf("src/main/assets/municipios.csv", "app/src/main/assets/municipios.csv").map { File(it) }.first { it.exists() }
        CitySearch.parse(f.readLines(Charsets.UTF_8).asSequence())
    }

    private fun labels(q: String, usage: Map<Int, Int> = emptyMap()) = CitySearch.search(cities, q, 3, usage).map { it.label }

    @Test
    fun baseCompletaComTodosOsEstados() {
        assertTrue(cities.size >= 5570)
        assertEquals(27, cities.map { it.uf }.toSet().size)
    }

    @Test
    fun exemploRibe() {
        assertEquals("Ribeirão Preto - SP", labels("Ribe").first())
        assertTrue(labels("ribe").contains("Ribeirão Pires - SP"))
    }

    @Test
    fun ignoraAcentosEMaiusculas() {
        assertEquals("São Paulo - SP", labels("SAO PAU").first())
        assertEquals("São Paulo - SP", labels("são paulo").first())
        assertEquals("Goiânia - GO", labels("goiania").first())
    }

    @Test
    fun minimoDeDoisCaracteres() {
        assertTrue(CitySearch.search(cities, "r").isEmpty())
        assertTrue(CitySearch.search(cities, " ").isEmpty())
        assertTrue(CitySearch.search(cities, "ri").isNotEmpty())
    }

    @Test
    fun filtraPorUfEBuscaPorPalavra() {
        assertEquals("Bom Jesus - RS", labels("bom jesus rs").first())
        assertEquals("Ribeirão Preto - SP", labels("Ribeirão Preto - SP").first())
        assertTrue(labels("preto").any { it.contains("Preto") })
        // "pr" pode ser o começo de "Preto" e não só a sigla do Paraná
        assertTrue(labels("rio pr").any { it.startsWith("Rio Preto") })
    }

    @Test
    fun cidadesJaUsadasVemPrimeiro() {
        val pires = cities.first { it.label == "Ribeirão Pires - SP" }
        assertEquals("Ribeirão Pires - SP", labels("ribe", mapOf(pires.ibge to 5)).first())
    }

    @Test
    fun resolveTextoDigitado() {
        assertEquals("SP", CitySearch.resolve(cities, "ribeirao preto")?.uf)
        assertNotNull(CitySearch.resolve(cities, "Santos - SP"))
        assertNull(CitySearch.resolve(cities, "Bom Jesus")) // existe em vários estados: ambíguo
        assertNull(CitySearch.resolve(cities, "Cidade Inventada"))
    }

    @Test
    fun distanciaEmLinhaReta() {
        val sp = cities.first { it.label == "São Paulo - SP" }
        val rp = cities.first { it.label == "Ribeirão Preto - SP" }
        val d = CitySearch.straightLineKm(sp, rp)
        assertTrue(d in 230.0..330.0)
    }
}
