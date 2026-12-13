package br.com.rotadagestao.domain

/**
 * Modelos de domínio puros (sem Android/Room) usados pelos cálculos.
 * Valores monetários SEMPRE em centavos (Long) para evitar erros de arredondamento.
 * Datas SEMPRE em "epoch day" (dias desde 01/01/1970), equivalente a LocalDate.toEpochDay().
 */

enum class PaymentStatus(val label: String) {
    PENDING("Pendente"),
    RECEIVED("Recebido"),
    PARTIAL("Recebido parcialmente")
}

enum class KmMode(val label: String) {
    MANUAL("Manual"),
    ODOMETER("Hodômetro"),
    GPS("GPS / rota")
}

/** Agrupamento usado nos relatórios. */
enum class CostGroup(val label: String, val direct: Boolean) {
    FUEL("Combustível", true),
    TOLL("Pedágios", true),
    OTHER_DIRECT("Alimentação e hospedagem", true),
    MAINTENANCE("Manutenção", false),
    OPERATIONAL("Outras despesas operacionais", false)
}

enum class ExpenseCategory(val label: String, val group: CostGroup) {
    FUEL("Combustível", CostGroup.FUEL),
    TOLL("Pedágio", CostGroup.TOLL),
    FOOD("Alimentação", CostGroup.OTHER_DIRECT),
    LODGING("Hospedagem", CostGroup.OTHER_DIRECT),
    MAINTENANCE("Manutenção", CostGroup.MAINTENANCE),
    TIRES("Pneus", CostGroup.MAINTENANCE),
    OIL_FILTERS("Óleo e filtros", CostGroup.MAINTENANCE),
    WASH("Lavagem", CostGroup.OPERATIONAL),
    DOCUMENTS("Documentação", CostGroup.OPERATIONAL),
    INSURANCE("Seguro", CostGroup.OPERATIONAL),
    IPVA("IPVA", CostGroup.OPERATIONAL),
    LICENSING("Licenciamento", CostGroup.OPERATIONAL),
    TRACKER("Rastreador", CostGroup.OPERATIONAL),
    TRUCK_INSTALLMENT("Parcelas do caminhão", CostGroup.OPERATIONAL),
    OTHER("Outras despesas", CostGroup.OPERATIONAL)
}

enum class PaymentMethod(val label: String) {
    CASH("Dinheiro"),
    PIX("Pix"),
    DEBIT("Cartão de débito"),
    CREDIT("Cartão de crédito"),
    FUEL_CARD("Cartão frota"),
    TRANSFER("Transferência / boleto"),
    OTHER("Outra")
}

data class TripRec(
    val id: Long,
    val truckId: Long,
    val departureDay: Long,
    val km: Double,
    val freightCents: Long,
    val receivedCents: Long,
    val receivedDay: Long?,
    val status: PaymentStatus,
    val loaded: Boolean
)

data class FuelRec(
    val id: Long,
    val truckId: Long,
    val tripId: Long?,
    val day: Long,
    val odometer: Double?,
    val liters: Double,
    val totalCents: Long,
    val fullTank: Boolean
)

data class ExpenseRec(
    val id: Long,
    val truckId: Long?,
    val tripId: Long?,
    val day: Long,
    val category: ExpenseCategory,
    val amountCents: Long,
    val personal: Boolean
)

data class MaintRec(
    val id: Long,
    val truckId: Long,
    val day: Long,
    val amountCents: Long
)

/** Pedágio individual de uma viagem. [day] = data de saída da viagem. */
data class TollRec(
    val id: Long,
    val tripId: Long,
    val truckId: Long,
    val day: Long,
    val amountCents: Long
)

data class RecurringRec(
    val id: Long,
    val dayOfMonth: Int,
    val startDay: Long,
    val endDay: Long?,
    val active: Boolean
)

/** Todos os registros necessários para os cálculos. */
data class Ledger(
    val trips: List<TripRec> = emptyList(),
    val fuels: List<FuelRec> = emptyList(),
    val expenses: List<ExpenseRec> = emptyList(),
    val maintenances: List<MaintRec> = emptyList(),
    val tolls: List<TollRec> = emptyList()
)
