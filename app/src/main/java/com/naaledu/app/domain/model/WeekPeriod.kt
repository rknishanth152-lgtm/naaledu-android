package com.naaledu.app.domain.model

import java.time.LocalDate

/** An inclusive pay period. Normally Sun–Sat, but "Settle today" can shorten it. */
data class WeekPeriod(
    val start: LocalDate,
    val end: LocalDate,
) {
    init {
        require(!end.isBefore(start)) { "WeekPeriod end ($end) is before start ($start)" }
    }

    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)

    val days: List<LocalDate>
        get() = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()

    val lengthInDays: Int get() = days.size
}
