package br.com.rotadagestao.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Confere o SQL das migrações manuais contra o esquema que o Room gera na compilação
 * (app/schemas/.../N.json). Se divergir, o app fecharia ao atualizar — então o build falha antes.
 */
class MigrationSchemaTest {

    private fun schema(version: Int): String? {
        val dirs = listOf(File("schemas"), File("app/schemas"))
        val f = dirs.flatMap { d -> d.walkTopDown().filter { it.name == "$version.json" }.toList() }.firstOrNull()
        if (f == null && System.getenv("CI") == "true") throw AssertionError("Esquema $version.json do Room não encontrado")
        return f?.readText()
    }

    private fun norm(s: String) = s.replace("\${TABLE_NAME}", "tolls").replace(Regex("\\s+"), " ").replace(" )", ")").trim()

    @Test
    fun tabelaDePedagiosIgualAoRoom() {
        val json = schema(3)
        assumeTrue("esquema só existe após compilar com KSP", json != null)
        val create = Regex("\"tableName\"\\s*:\\s*\"tolls\"\\s*,\\s*\"createSql\"\\s*:\\s*\"([^\"]*)\"").find(json!!)?.groupValues?.get(1)
        assertTrue("tabela tolls ausente no esquema", create != null)
        assertEquals(norm(create!!), norm(MigrationSql.CREATE_TOLLS))
        val indexSql = Regex("\"createSql\"\\s*:\\s*\"(CREATE INDEX[^\"]*index_tolls_[^\"]*)\"").findAll(json).map { norm(it.groupValues[1]) }.toSet()
        assertEquals(indexSql, MigrationSql.V2_TO_V3.drop(1).map { norm(it) }.toSet())
    }

    @Test
    fun colunasDeCidadeNasViagens() {
        val json = schema(3)
        assumeTrue(json != null)
        val trips = Regex("\"tableName\"\\s*:\\s*\"trips\"\\s*,\\s*\"createSql\"\\s*:\\s*\"([^\"]*)\"").find(json!!)!!.groupValues[1]
        listOf("`originUf` TEXT,", "`originIbge` INTEGER,", "`destinationUf` TEXT,", "`destinationIbge` INTEGER,").forEach {
            assertTrue("coluna ausente ou diferente: $it", trips.contains(it))
        }
    }
}
