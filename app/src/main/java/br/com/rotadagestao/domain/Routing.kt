package br.com.rotadagestao.domain

/**
 * Etapas REAIS do cálculo de rota. A porcentagem só avança quando uma etapa termina de verdade
 * (etapas concluídas ÷ total). Durante a consulta ao serviço, a interface mostra também uma
 * animação indeterminada, porque o servidor não informa o andamento da resposta.
 */
enum class RouteStage(val label: String, val detail: String) {
    COORDINATES("Obtendo coordenadas", "Buscando as coordenadas das cidades na base do IBGE do aparelho."),
    PREPARING("Preparando origem e destino", "Conferindo a conexão e as rotas já calculadas antes."),
    QUERYING("Consultando o serviço de rotas", "Calculando a distância pela estrada entre origem e destino."),
    PROCESSING("Processando distância e percurso", "Lendo a distância e o tempo estimado da rota."),
    FINISHING("Finalizando o cálculo", "Salvando o resultado no aparelho para as próximas viagens.");

    /** Porcentagem quando esta etapa COMEÇA (etapas anteriores concluídas). */
    val startPercent: Int get() = ordinal * 100 / entries.size

    companion object { const val DONE_PERCENT = 100 }
}

enum class RouteError(val message: String, val retryable: Boolean) {
    MISSING_CITY("Escolha a origem e o destino na lista de cidades para calcular a rota.", false),
    SAME_CITY("Origem e destino são a mesma cidade.", false),
    OFFLINE("Sem conexão com a internet. Tente de novo quando tiver sinal ou digite a quilometragem.", true),
    TIMEOUT("O serviço de rotas demorou demais para responder (limite de tempo atingido).", true),
    BUSY("O serviço de rotas está sobrecarregado no momento. Aguarde alguns segundos e tente de novo.", true),
    UNAVAILABLE("O serviço de rotas está indisponível agora. Tente novamente mais tarde.", true),
    NO_ROUTE("Não foi encontrada rota por estrada entre essas cidades.", false),
    INVALID_RESPONSE("O serviço de rotas respondeu de forma inesperada.", true),
    UNKNOWN("Não foi possível calcular a rota.", true)
}

data class RouteResult(val distanceMeters: Double, val durationSeconds: Double, val fromCache: Boolean = false) {
    val km: Double get() = Math.round(distanceMeters / 100.0) / 10.0
    /** "4 h 05 min" */
    val durationText: String get() {
        val totalMin = Math.round(durationSeconds / 60.0)
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "$h h " + m.toString().padStart(2, '0') + " min" else "$m min"
    }
}

sealed class RouteOutcome {
    data class Success(val result: RouteResult) : RouteOutcome()
    data class Failure(val error: RouteError, val detail: String? = null) : RouteOutcome()
}

object RouteParsing {
    private val CODE = Regex("\"code\"\\s*:\\s*\"([A-Za-z]+)\"")
    // Com 2 pontos há uma única "perna": a distância dela é igual à da rota.
    private val DISTANCE = Regex("\"distance\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")
    private val DURATION = Regex("\"duration\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)")

    /** Interpreta a resposta do OSRM (/route/v1/driving). */
    fun parseOsrm(httpCode: Int, body: String?): RouteOutcome {
        if (httpCode == 429) return RouteOutcome.Failure(RouteError.BUSY)
        if (httpCode >= 500) return RouteOutcome.Failure(RouteError.UNAVAILABLE, "HTTP $httpCode")
        val text = body ?: return RouteOutcome.Failure(RouteError.INVALID_RESPONSE)
        val code = CODE.find(text)?.groupValues?.get(1)
        when (code) {
            "Ok" -> Unit
            "NoRoute", "NoSegment" -> return RouteOutcome.Failure(RouteError.NO_ROUTE)
            "TooBig", "InvalidQuery", "InvalidValue", "InvalidOptions", "InvalidUrl", "InvalidService", "InvalidVersion" ->
                return RouteOutcome.Failure(RouteError.INVALID_RESPONSE, code)
            null -> return RouteOutcome.Failure(if (httpCode in 400..499) RouteError.UNAVAILABLE else RouteError.INVALID_RESPONSE, "HTTP $httpCode")
            else -> return RouteOutcome.Failure(RouteError.UNKNOWN, code)
        }
        val dist = DISTANCE.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
        val dur = DURATION.find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        if (dist == null || dist <= 0.0) return RouteOutcome.Failure(RouteError.INVALID_RESPONSE, "sem distância")
        return RouteOutcome.Success(RouteResult(dist, dur))
    }

    /** URL do OSRM. Atenção: o OSRM usa longitude,latitude. */
    fun osrmUrl(base: String, from: City, to: City): String =
        base.trimEnd('/') + "/route/v1/driving/" +
            coord(from.longitude) + "," + coord(from.latitude) + ";" + coord(to.longitude) + "," + coord(to.latitude) +
            "?overview=false&alternatives=false&steps=false"

    private fun coord(v: Double): String = String.format(java.util.Locale.US, "%.5f", v)

    fun cacheKey(from: City, to: City): String = "${from.ibge}-${to.ibge}"
}
