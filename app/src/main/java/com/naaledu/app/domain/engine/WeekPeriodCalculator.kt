package com.naaledu.app.domain.engine

import com.naaledu.app.domain.model.WeekPeriod
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Result of "Settle today": the closed (shortened) week and the week that starts tomorrow. */
data class SettleTodayResult(
    val closedWeek: WeekPeriod,
    val nextWeek: WeekPeriod,
)

/**
 * Pay periods end on the farm's settle day (Saturday by default → Sun–Sat weeks).
 * "Settle today" closes the current period at today; the next one runs from tomorrow
 * through the next settle day.
 */
object WeekPeriodCalculator {

    /** Default period containing [date]: ends on the next-or-same settle day, starts 6 days earlier. */
    fun defaultPeriodContaining(date: LocalDate, settleDay: DayOfWeek = DayOfWeek.SATURDAY): WeekPeriod {
        val end = date.with(TemporalAdjusters.nextOrSame(settleDay))
        return WeekPeriod(start = end.minusDays(6), end = end)
    }

    /**
     * Current period for [date], honouring an earlier early close. [lastClosedEnd] is the end
     * date of the most recent settled-early period (null if none).
     */
    fun periodContaining(
        date: LocalDate,
        settleDay: DayOfWeek = DayOfWeek.SATURDAY,
        lastClosedEnd: LocalDate? = null,
    ): WeekPeriod {
        val default = defaultPeriodContaining(date, settleDay)
        if (lastClosedEnd == null || !date.isAfter(lastClosedEnd)) return default
        val shortenedStart = lastClosedEnd.plusDays(1)
        val shortenedEnd = shortenedStart.with(TemporalAdjusters.nextOrSame(settleDay))
        return if (!date.isAfter(shortenedEnd)) WeekPeriod(shortenedStart, shortenedEnd) else default
    }

    fun settleToday(current: WeekPeriod, today: LocalDate, settleDay: DayOfWeek = DayOfWeek.SATURDAY): SettleTodayResult {
        require(today in current) { "Today ($today) is outside the current period $current" }
        val closed = WeekPeriod(current.start, today)
        val nextStart = today.plusDays(1)
        val nextEnd = nextStart.with(TemporalAdjusters.nextOrSame(settleDay))
        return SettleTodayResult(closedWeek = closed, nextWeek = WeekPeriod(nextStart, nextEnd))
    }

    /** Previous / next default week, for the "‹ Last week" and "Next ›" arrows. */
    fun shift(period: WeekPeriod, weeks: Long, settleDay: DayOfWeek = DayOfWeek.SATURDAY): WeekPeriod =
        defaultPeriodContaining(period.end.plusWeeks(weeks), settleDay)
}
