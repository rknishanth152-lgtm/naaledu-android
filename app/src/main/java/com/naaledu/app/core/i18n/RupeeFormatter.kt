package com.naaledu.app.core.i18n

/**
 * Indian-grouped rupee text from Long paise: 12000000L -> "₹1,20,000", 22550L -> "₹225.50".
 * Pure Kotlin (no java.text Locale data) so output is identical on every device and in JVM tests.
 * Digits stay Latin in both EN and தமிழ், matching how cash amounts are written in Tamil Nadu.
 */
object RupeeFormatter {

    const val SYMBOL: String = "₹"
    private const val MINUS: String = "-"

    /** "₹2,450", "₹225.50", "-₹350". Paise are shown only when non-zero. */
    fun format(paise: Long): String {
        val negative = paise < 0
        val abs = when {
            paise == Long.MIN_VALUE -> Long.MAX_VALUE
            negative -> -paise
            else -> paise
        }
        val rupees = abs / 100
        val fraction = abs % 100
        val body = buildString {
            append(SYMBOL)
            append(groupIndian(rupees))
            if (fraction != 0L) {
                append('.')
                append(fraction.toString().padStart(2, '0'))
            }
        }
        return if (negative) MINUS + body else body
    }

    /** Breakdown-line form: "+ ₹250", "− ₹100" (true minus sign U+2212 for legibility). */
    fun formatSigned(paise: Long, isCredit: Boolean): String =
        (if (isCredit) "+ " else "− ") + format(if (paise < 0) -paise else paise)

    /** Indian digit grouping: last three digits, then pairs. 12345678 -> "1,23,45,678". */
    fun groupIndian(value: Long): String {
        require(value >= 0) { "groupIndian expects a non-negative value" }
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val head = digits.substring(0, digits.length - 3)
        val tail = digits.substring(digits.length - 3)
        val sb = StringBuilder()
        val firstPair = head.length % 2
        if (firstPair == 1) sb.append(head[0])
        var i = firstPair
        while (i < head.length) {
            if (sb.isNotEmpty()) sb.append(',')
            sb.append(head, i, i + 2)
            i += 2
        }
        return sb.append(',').append(tail).toString()
    }

    /** Parses keypad digits (whole rupees) into paise; null when empty or overflowing Long. */
    fun rupeesDigitsToPaise(digits: String): Long? {
        if (digits.isEmpty() || !digits.all(Char::isDigit)) return null
        val rupees = digits.toLongOrNull() ?: return null
        if (rupees > Long.MAX_VALUE / 100L) return null
        return rupees * 100L
    }
}

/**
 * Days worked from half-day units (5½ days = 11 units).
 *  - Weekly Pay card: "5½"
 *  - Week register (notebook style): "5 1/2"
 */
object DayCountFormatter {

    fun fraction(halfDayUnits: Int): String {
        require(halfDayUnits >= 0) { "halfDayUnits must be non-negative" }
        val whole = halfDayUnits / 2
        val hasHalf = halfDayUnits % 2 == 1
        return when {
            !hasHalf -> whole.toString()
            whole == 0 -> "½"
            else -> "$whole½"
        }
    }

    fun register(halfDayUnits: Int): String {
        require(halfDayUnits >= 0) { "halfDayUnits must be non-negative" }
        val whole = halfDayUnits / 2
        val hasHalf = halfDayUnits % 2 == 1
        return when {
            !hasHalf -> whole.toString()
            whole == 0 -> "1/2"
            else -> "$whole 1/2"
        }
    }

    /**
     * Quantity to pass to Android `<plurals>` for day counts:
     * 1 (singular) for ½ day (1) or 1 full day (2); 2 (plural) for 0 or >= 1½ days.
     */
    fun pluralQuantity(halfDayUnits: Int): Int {
        require(halfDayUnits >= 0) { "halfDayUnits must be non-negative" }
        return if (halfDayUnits == 1 || halfDayUnits == 2) 1 else 2
    }
}
