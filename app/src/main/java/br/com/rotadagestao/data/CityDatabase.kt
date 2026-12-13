package br.com.rotadagestao.data

import android.content.Context
import br.com.rotadagestao.domain.City
import br.com.rotadagestao.domain.CitySearch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Base de municípios do IBGE embutida no app (assets/municipios.csv: 5.571 cidades, todas as UFs).
 * Carregada uma única vez, em segundo plano, e mantida em memória (~250 KB). Não usa internet.
 */
object CityDatabase {
    private val _cities = MutableStateFlow<List<City>>(emptyList())
    val cities: StateFlow<List<City>> = _cities

    @Volatile private var loading = false

    /** Chamar fora da thread principal. */
    fun load(context: Context) {
        if (_cities.value.isNotEmpty() || loading) return
        synchronized(this) {
            if (_cities.value.isNotEmpty() || loading) return
            loading = true
        }
        try {
            val list = context.applicationContext.assets.open("municipios.csv").bufferedReader(Charsets.UTF_8).useLines { CitySearch.parse(it) }
            _cities.value = list
        } finally {
            loading = false
        }
    }

    fun byIbge(code: Int?): City? = if (code == null) null else _cities.value.firstOrNull { it.ibge == code }
}
