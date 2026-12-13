package br.com.rotadagestao.domain

/** Resultado da leitura dos campos de pedágio do formulário. */
data class TollInput(
    /** Valores em centavos, na ordem (null = campo inválido ou vazio). */
    val values: List<Long?>,
    /** Índices (0..) com valor vazio ou inválido. */
    val invalid: List<Int>
) {
    /** Soma em tempo real dos valores já válidos. */
    val totalCents: Long get() = values.sumOf { it ?: 0L }
    val isValid: Boolean get() = invalid.isEmpty()
}

object Tolls {
    /** Lê os textos digitados ("25,50", "30") em centavos. Não aceita negativos nem vazio. */
    fun read(texts: List<String>): TollInput {
        val values = texts.map { t -> if (t.isBlank()) null else Formats.parseMoney(t)?.takeIf { it >= 0 } }
        return TollInput(values, values.indices.filter { values[it] == null })
    }

    /** Ajusta a lista ao número de pedágios escolhido, preservando os valores já digitados. */
    fun resize(texts: List<String>, count: Int): List<String> =
        if (count <= texts.size) texts.take(count) else texts + List(count - texts.size) { "" }

    /** Quantos valores preenchidos seriam perdidos ao reduzir para [count]. */
    fun filledLost(texts: List<String>, count: Int): Int = texts.drop(count).count { it.isNotBlank() }
}
