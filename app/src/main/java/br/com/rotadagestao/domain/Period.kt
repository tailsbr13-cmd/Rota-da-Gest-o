package br.com.rotadagestao.domain

import java.time.LocalDate
import java.time.YearMonth

/** Intervalo fechado de dias (epoch day). */
data class DayRange(val start: Long, val end: Long) {
    operator fun contains(day: Long): Boolean = day in start..end

    companion object {
        fun of(ym: YearMonth) = DayRange(ym.atDay(1).toEpochDay(), ym.atEndOfMonth().toEpochDay())
    }
}

sealed class Period {
    abstract fun range(today: LocalDate): DayRange
    abstract fun label(today: LocalDate): String

    object CurrentMonth : Period() {
        override fun range(today: LocalDate) = DayRange.of(YearMonth.from(today))
        override fun label(today: LocalDate) = "Mês atual"
    }

    object PreviousMonth : Period() {
        override fun range(today: LocalDate) = DayRange.of(YearMonth.from(today).minusMonths(1))
        override fun label(today: LocalDate) = "Mês anterior"
    }

    data class Month(val year: Int, val month: Int) : Period() {
        override fun range(today: LocalDate) = DayRange.of(YearMonth.of(year, month))
        override fun label(today: LocalDate) = Formats.monthTitle(year, month)
    }

    data class Year(val year: Int) : Period() {
        override fun range(today: LocalDate) =
            DayRange(LocalDate.of(year, 1, 1).toEpochDay(), LocalDate.of(year, 12, 31).toEpochDay())
        override fun label(today: LocalDate) = "Ano $year"
    }

    data class Custom(val startDay: Long, val endDay: Long) : Period() {
        override fun range(today: LocalDate) = DayRange(minOf(startDay, endDay), maxOf(startDay, endDay))
        override fun label(today: LocalDate) = Formats.date(minOf(startDay, endDay)) + " a " + Formats.date(maxOf(startDay, endDay))
    }
}

fun yearMonthKey(ym: YearMonth): String = ym.year.toString() + "-" + ym.monthValue.toString().padStart(2, '0')

fun yearMonthOf(epochDay: Long): YearMonth = YearMonth.from(LocalDate.ofEpochDay(epochDay))
