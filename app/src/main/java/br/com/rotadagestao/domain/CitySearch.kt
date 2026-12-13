package br.com.rotadagestao.domain

import java.text.Normalizer

/** Município brasileiro (base IBGE embutida no app, funciona offline). */
data class City(
    val ibge: Int,
    val name: String,
    val uf: String,
    val latitude: Double,
    val longitude: Double,
    val population: Int
) {
    /** "Ribeirão Preto - SP" */
    val label: String get() = "$name - $uf"
    internal val key: String = CitySearch.normalize(name)
    internal val words: List<String> = key.split(' ')
}

object CitySearch {

    const val MIN_CHARS = 2

    val UFS = setOf(
        "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA",
        "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"
    )

    private val MARKS = Regex("\\p{Mn}+")
    private val NON_ALNUM = Regex("[^a-z0-9]+")

    /** "São José do Rio Preto" -> "sao jose do rio preto" (sem acentos, minúsculas, pontuação vira espaço). */
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase()
            .replace(NON_ALNUM, " ")
            .trim()

    /** Lê o arquivo municipios.csv (ibge;nome;uf;latitude;longitude;populacao). Linhas com # são comentários. */
    fun parse(lines: Sequence<String>): List<City> = lines
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .mapNotNull { line ->
            val p = line.split(';')
            if (p.size < 6) null
            else runCatching {
                City(p[0].trim().toInt(), p[1].trim(), p[2].trim(), p[3].trim().toDouble(), p[4].trim().toDouble(), p[5].trim().toInt())
            }.getOrNull()
        }
        .toList()

    /**
     * Sugestões para o texto digitado.
     * Ordem: nome igual > nome começa com o texto > alguma palavra começa com o texto > contém o texto.
     * Dentro de cada grupo: cidades já usadas pelo motorista ([usage]) e depois as mais populosas.
     * Aceita a UF no fim ("ribeirao sp", "Ribeirão Preto - SP") para filtrar o estado.
     */
    fun search(cities: List<City>, query: String, limit: Int = 6, usage: Map<Int, Int> = emptyMap()): List<City> {
        val q = normalize(query)
        if (q.length < MIN_CHARS) return emptyList()

        val tokens = q.split(' ')
        var text = q
        var ufFilter: String? = null
        if (tokens.size >= 2 && tokens.last().length == 2 && tokens.last().uppercase() in UFS) {
            ufFilter = tokens.last().uppercase()
            text = tokens.dropLast(1).joinToString(" ")
        }

        fun run(t: String, uf: String?): List<Pair<Int, City>> {
            if (t.length < MIN_CHARS && uf == null) return emptyList()
            val scored = ArrayList<Pair<Int, City>>()
            for (c in cities) {
                if (uf != null && c.uf != uf) continue
                val tier = when {
                    t.isEmpty() -> 3
                    c.key == t -> 0
                    c.key.startsWith(t) -> 1
                    c.words.any { it.startsWith(t) } || (t.contains(' ') && c.key.contains(" $t")) -> 2
                    t.length >= 3 && c.key.contains(t) -> 3
                    else -> continue
                }
                scored += tier to c
            }
            return scored.sortedWith(
                compareBy<Pair<Int, City>> { it.first }
                    .thenByDescending { usage[it.second.ibge] ?: 0 }
                    .thenByDescending { it.second.population }
                    .thenBy { it.second.key }
            )
        }

        val plain = run(q, null)
        if (ufFilter == null) return plain.take(limit).map { it.second }
        // "rio pr": primeiro quem começa com o texto inteiro (Rio Preto, Rio Pardo...), depois o filtro por UF (PR).
        val strong = plain.filter { it.first <= 1 }.map { it.second }
        val byUf = run(text, ufFilter).map { it.second }
        val merged = (strong + byUf + plain.map { it.second }).distinctBy { it.ibge }
        return merged.take(limit)
    }

    /** Resolve um texto digitado à mão para uma cidade, apenas quando não há ambiguidade. */
    fun resolve(cities: List<City>, text: String): City? {
        val q = normalize(text)
        if (q.isEmpty()) return null
        cities.firstOrNull { normalize(it.label) == q }?.let { return it }
        val byName = cities.filter { it.key == q }
        return byName.singleOrNull()
    }

    /** Distância em linha reta (km), para futuras estimativas de rota. A distância rodoviária real é maior. */
    fun straightLineKm(a: City, b: City): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(a.latitude)) * Math.cos(Math.toRadians(b.latitude)) * Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return 2 * r * Math.asin(Math.sqrt(h))
    }
}
