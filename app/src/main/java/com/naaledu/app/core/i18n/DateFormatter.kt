package com.naaledu.app.core.i18n

import androidx.annotation.StringRes
import com.naaledu.app.R
import com.naaledu.app.domain.model.GroupColor
import com.naaledu.app.domain.model.MoneyReason
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure-Kotlin bilingual date & label formatters so dates look clean and natural in both EN and தமிழ்.
 */
object DateFormatter {

    private val EN_MONTHS = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )
    private val TA_MONTHS = arrayOf(
        "ஜன", "பிப்", "மார்", "ஏப்", "மே", "ஜூன்",
        "ஜூலை", "ஆக", "செப்", "அக்", "நவ", "டிச",
    )
    private val EN_DAYS_SHORT = mapOf(
        DayOfWeek.SUNDAY to "Sun",
        DayOfWeek.MONDAY to "Mon",
        DayOfWeek.TUESDAY to "Tue",
        DayOfWeek.WEDNESDAY to "Wed",
        DayOfWeek.THURSDAY to "Thu",
        DayOfWeek.FRIDAY to "Fri",
        DayOfWeek.SATURDAY to "Sat",
    )
    private val TA_DAYS_SHORT = mapOf(
        DayOfWeek.SUNDAY to "ஞாயிறு",
        DayOfWeek.MONDAY to "திங்கள்",
        DayOfWeek.TUESDAY to "செவ்வாய்",
        DayOfWeek.WEDNESDAY to "புதன்",
        DayOfWeek.THURSDAY to "வியாழன்",
        DayOfWeek.FRIDAY to "வெள்ளி",
        DayOfWeek.SATURDAY to "சனி",
    )
    private val TA_DAYS_COMPACT = mapOf(
        DayOfWeek.SUNDAY to "ஞாயி",
        DayOfWeek.MONDAY to "திங்",
        DayOfWeek.TUESDAY to "செவ்",
        DayOfWeek.WEDNESDAY to "புதன்",
        DayOfWeek.THURSDAY to "வியா",
        DayOfWeek.FRIDAY to "வெள்",
        DayOfWeek.SATURDAY to "சனி",
    )

    private val TIME_FMT = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    private val EN_MONTHS_FULL = arrayOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    private val TA_MONTHS_FULL = arrayOf(
        "ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்",
        "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்",
    )

    fun shortDate(date: LocalDate, language: AppLanguage): String {
        val monthIdx = date.month.value - 1
        return if (language == AppLanguage.TAMIL) {
            "${date.dayOfMonth} ${TA_MONTHS[monthIdx]}"
        } else {
            "${date.dayOfMonth} ${EN_MONTHS[monthIdx]}"
        }
    }

    fun shortDateWithYear(date: LocalDate, language: AppLanguage): String =
        "${shortDate(date, language)} ${date.year}"

    fun monthYear(month: YearMonth, language: AppLanguage): String {
        val idx = month.monthValue - 1
        val name = if (language == AppLanguage.TAMIL) TA_MONTHS_FULL[idx] else EN_MONTHS_FULL[idx]
        return "$name ${month.year}"
    }

    fun dayAndShortDate(date: LocalDate, language: AppLanguage): String {
        val day = if (language == AppLanguage.TAMIL) {
            TA_DAYS_SHORT[date.dayOfWeek].orEmpty()
        } else {
            EN_DAYS_SHORT[date.dayOfWeek].orEmpty()
        }
        return "$day, ${shortDate(date, language)}"
    }

    fun compactWeekday(dayOfWeek: DayOfWeek, language: AppLanguage): String =
        if (language == AppLanguage.TAMIL) {
            TA_DAYS_COMPACT[dayOfWeek].orEmpty()
        } else {
            EN_DAYS_SHORT[dayOfWeek].orEmpty()
        }

    fun weekRange(start: LocalDate, end: LocalDate, language: AppLanguage): String =
        "${shortDate(start, language)} – ${shortDate(end, language)}"

    fun shortTime(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(TIME_FMT)

    @StringRes
    fun dayOfWeekRes(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
        DayOfWeek.SUNDAY -> R.string.day_sunday
        DayOfWeek.MONDAY -> R.string.day_monday
        DayOfWeek.TUESDAY -> R.string.day_tuesday
        DayOfWeek.WEDNESDAY -> R.string.day_wednesday
        DayOfWeek.THURSDAY -> R.string.day_thursday
        DayOfWeek.FRIDAY -> R.string.day_friday
        DayOfWeek.SATURDAY -> R.string.day_saturday
    }

    @StringRes
    fun registerDayHeaderRes(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
        DayOfWeek.SUNDAY -> R.string.reg_day_su
        DayOfWeek.MONDAY -> R.string.reg_day_mo
        DayOfWeek.TUESDAY -> R.string.reg_day_tu
        DayOfWeek.WEDNESDAY -> R.string.reg_day_we
        DayOfWeek.THURSDAY -> R.string.reg_day_th
        DayOfWeek.FRIDAY -> R.string.reg_day_fr
        DayOfWeek.SATURDAY -> R.string.reg_day_sa
    }

    @StringRes
    fun reasonRes(reason: MoneyReason): Int = when (reason) {
        MoneyReason.OVERTIME -> R.string.reason_overtime
        MoneyReason.BONUS -> R.string.reason_bonus
        MoneyReason.TEA_FOOD -> R.string.reason_tea_food
        MoneyReason.CAME_LATE -> R.string.reason_came_late
        MoneyReason.LEFT_EARLY -> R.string.reason_left_early
        MoneyReason.DAMAGE -> R.string.reason_damage
        MoneyReason.FAMILY_NEED -> R.string.reason_family_need
        MoneyReason.MEDICAL -> R.string.reason_medical
        MoneyReason.OTHER -> R.string.reason_other
    }

    @StringRes
    fun groupColorRes(color: GroupColor): Int = when (color) {
        GroupColor.VIOLET -> R.string.group_color_violet
        GroupColor.TEAL -> R.string.group_color_teal
        GroupColor.ORCHID -> R.string.group_color_orchid
        GroupColor.BRONZE -> R.string.group_color_bronze
        GroupColor.UMBER -> R.string.group_color_umber
        GroupColor.SLATE -> R.string.group_color_slate
    }
}
