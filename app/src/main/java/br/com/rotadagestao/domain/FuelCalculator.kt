package br.com.rotadagestao.domain

data class Consumption(val km: Double, val liters: Double) {
    val kmPerLiter: Double get() = km / liters
}

object FuelCalculator {

    /**
     * Média de consumo pelo método "tanque cheio a tanque cheio":
     * entre dois abastecimentos de TANQUE CHEIO consecutivos (com hodômetro informado),
     * km = hodômetro final - hodômetro inicial e litros = soma dos litros abastecidos depois do
     * primeiro até o segundo (inclusive, contando abastecimentos parciais no meio).
     *
     * Só conta trechos que terminam dentro do período. Retorna null quando não há dados
     * suficientes — nunca apresenta média imprecisa.
     * Cada caminhão é calculado separadamente e depois somado (frota).
     */
    fun consumption(fuels: List<FuelRec>, range: DayRange?): Consumption? {
        var totalKm = 0.0
        var totalLiters = 0.0
        for ((_, list) in fuels.groupBy { it.truckId }) {
            val sorted = list.sortedWith(compareBy<FuelRec>({ it.day }, { it.odometer ?: Double.MAX_VALUE }, { it.id }))
            var anchorOdo: Double? = null
            var acc = 0.0
            for (f in sorted) {
                if (anchorOdo == null) {
                    if (f.fullTank && f.odometer != null) {
                        anchorOdo = f.odometer
                        acc = 0.0
                    }
                    continue
                }
                acc += f.liters
                if (f.fullTank) {
                    val odo = f.odometer
                    if (odo != null && odo > anchorOdo && acc > 0.0) {
                        if (range == null || f.day in range) {
                            totalKm += odo - anchorOdo
                            totalLiters += acc
                        }
                        anchorOdo = odo
                        acc = 0.0
                    } else {
                        // Tanque cheio sem hodômetro válido: quebra a sequência para não distorcer a média.
                        anchorOdo = if (odo != null && odo > 0) odo else null
                        acc = 0.0
                    }
                }
            }
        }
        if (totalLiters <= 0.0 || totalKm <= 0.0) return null
        return Consumption(totalKm, totalLiters)
    }

    /** Preço por litro em centavos (arredondado). null se litros = 0. */
    fun pricePerLiterCents(totalCents: Long, liters: Double): Long? =
        if (liters > 0.0) Math.round(totalCents / liters) else null

    /** Total = litros x preço por litro (em centavos). */
    fun totalCents(liters: Double, pricePerLiterCents: Long): Long = Math.round(liters * pricePerLiterCents)
}
