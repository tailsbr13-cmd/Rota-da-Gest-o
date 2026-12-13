package br.com.rotadagestao.domain

import java.time.LocalDate
import java.time.YearMonth

data class PendingOccurrence(val recurringId: Long, val periodKey: String, val day: Long)

object RecurrenceCalculator {

    /**
     * Lista os lançamentos mensais que ainda precisam ser gerados até [today].
     * [existing] = chaves "id|AAAA-MM" já geradas — garante que nada seja lançado em duplicidade.
     * Dia do mês maior que o tamanho do mês (ex.: 31 em fevereiro) usa o último dia.
     */
    fun pending(items: List<RecurringRec>, existing: Set<String>, today: LocalDate): List<PendingOccurrence> {
        val out = mutableListOf<PendingOccurrence>()
        val todayDay = today.toEpochDay()
        val lastYm = YearMonth.from(today)
        for (r in items) {
            if (!r.active) continue
            var ym = YearMonth.from(LocalDate.ofEpochDay(r.startDay))
            var guard = 0
            while (!ym.isAfter(lastYm) && guard < 240) {
                guard++
                val dom = r.dayOfMonth.coerceIn(1, ym.lengthOfMonth())
                val day = ym.atDay(dom).toEpochDay()
                val key = yearMonthKey(ym)
                val inWindow = day >= r.startDay && day <= todayDay && (r.endDay == null || day <= r.endDay)
                if (inWindow && !existing.contains(r.id.toString() + "|" + key)) {
                    out += PendingOccurrence(r.id, key, day)
                }
                ym = ym.plusMonths(1)
            }
        }
        return out
    }
}
