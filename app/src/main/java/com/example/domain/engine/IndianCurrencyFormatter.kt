package com.example.domain.engine

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object IndianCurrencyFormatter {

    private val ONE_HUNDRED = BigDecimal(100)

    /**
     * Formats an amount in paise using exact Indian numbering system:
     * e.g., 10000000 paise -> "₹1,00,000", 12545050 -> "₹1,25,450.50"
     */
    fun formatPaise(paise: Long, showDecimals: Boolean = false, showPlusSign: Boolean = false): String {
        val negative = paise < 0L
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val remPaise = (absPaise % 100L).toInt()

        val formattedInt = formatIndianInteger(rupees)
        val decimalPart = if (showDecimals || remPaise != 0) {
            ".${remPaise.toString().padStart(2, '0')}"
        } else {
            ""
        }
        val sign = when {
            negative -> "-"
            showPlusSign && paise > 0L -> "+"
            else -> ""
        }
        return "${sign}₹$formattedInt$decimalPart"
    }

    /**
     * Formats compact Indian units: ₹1.25 Cr, ₹4.50 L, ₹85.2K, or exact below ₹10,000.
     */
    fun formatCompactPaise(paise: Long): String {
        val negative = paise < 0L
        val absRupees = BigDecimal(abs(paise)).divide(ONE_HUNDRED, 4, RoundingMode.HALF_UP)
        val sign = if (negative) "-" else ""
        val crore = BigDecimal("10000000")
        val lakh = BigDecimal("100000")
        val tenThousand = BigDecimal("10000")
        val thousand = BigDecimal("1000")

        return when {
            absRupees >= crore -> {
                val v = absRupees.divide(crore, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                "${sign}₹$v Cr"
            }
            absRupees >= lakh -> {
                val v = absRupees.divide(lakh, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                "${sign}₹$v L"
            }
            absRupees >= tenThousand -> {
                val v = absRupees.divide(thousand, 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                "${sign}₹${v}K"
            }
            else -> formatPaise(paise, showDecimals = false)
        }
    }

    fun formatIndianInteger(value: Long): String {
        val str = value.toString()
        if (str.length <= 3) return str
        val lastThree = str.substring(str.length - 3)
        val rest = str.substring(0, str.length - 3)
        val sb = StringBuilder()
        var idx = rest.length
        while (idx > 2) {
            sb.insert(0, "," + rest.substring(idx - 2, idx))
            idx -= 2
        }
        sb.insert(0, rest.substring(0, idx))
        sb.append(",").append(lastThree)
        return sb.toString()
    }

    /**
     * Parses a user-entered rupee string (with optional commas or ₹) into exact Long paise via BigDecimal.
     */
    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim().replace("₹", "").replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            bd.multiply(ONE_HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun parsePercentToBps(input: String): Long? {
        val cleaned = input.trim().replace("%", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        return try {
            val bd = BigDecimal(cleaned)
            bd.multiply(ONE_HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatBpsAsPercent(bps: Long): String {
        val bd = BigDecimal(bps).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP).stripTrailingZeros()
        return "${bd.toPlainString()}%"
    }

    fun paiseToPlainRupees(paise: Long): String {
        val bd = BigDecimal(paise).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP).stripTrailingZeros()
        return bd.toPlainString()
    }

    fun bpsToPlainPercent(bps: Long): String {
        val bd = BigDecimal(bps).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP).stripTrailingZeros()
        return bd.toPlainString()
    }
}

object FinanceDateUtils {

    private val shortDateFormat = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
    private val dayMonthFormat = SimpleDateFormat("dd MMM", Locale.ENGLISH)
    private val monthYearFormat = SimpleDateFormat("MMM yyyy", Locale.ENGLISH)
    private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
    private val isoDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH)

    fun formatDate(millis: Long): String = synchronized(shortDateFormat) {
        if (millis <= 0L) "—" else shortDateFormat.format(Date(millis))
    }

    fun formatDayMonth(millis: Long): String = synchronized(dayMonthFormat) {
        if (millis <= 0L) "—" else dayMonthFormat.format(Date(millis))
    }

    fun formatMonthYear(millis: Long): String = synchronized(monthYearFormat) {
        if (millis <= 0L) "—" else monthYearFormat.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String = synchronized(dateTimeFormat) {
        if (millis <= 0L) "—" else dateTimeFormat.format(Date(millis))
    }

    fun formatIsoDate(millis: Long): String = synchronized(isoDateFormat) {
        if (millis <= 0L) "" else isoDateFormat.format(Date(millis))
    }

    fun parseIsoDate(iso: String): Long? = synchronized(isoDateFormat) {
        try {
            isoDateFormat.isLenient = false
            isoDateFormat.parse(iso.trim())?.time
        } catch (_: Exception) {
            null
        }
    }

    fun startOfDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDay(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun addMonths(millis: Long, months: Int, preferredDay: Int? = null): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            add(Calendar.MONTH, months)
            if (preferredDay != null) {
                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, preferredDay.coerceIn(1, maxDay))
            }
        }
        return cal.timeInMillis
    }

    fun addDays(millis: Long, days: Int): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            add(Calendar.DAY_OF_YEAR, days)
        }
        return cal.timeInMillis
    }

    fun daysBetween(startMillis: Long, endMillis: Long): Long {
        if (endMillis <= startMillis) return 0L
        val s = startOfDay(startMillis)
        val e = startOfDay(endMillis)
        return (((e - s) + 43_200_000L) / 86_400_000L).coerceAtLeast(0L)
    }

    /**
     * Exact calendar-aware fractional months between two timestamps, handling leap years and
     * 28/29/30/31 day months cleanly so 1 Jan -> 1 Mar is exactly 2.0 months.
     */
    fun exactMonthsBetween(startMillis: Long, endMillis: Long): BigDecimal {
        if (endMillis <= startMillis) return BigDecimal.ZERO
        val start = Calendar.getInstance().apply { timeInMillis = startOfDay(startMillis) }
        val end = Calendar.getInstance().apply { timeInMillis = startOfDay(endMillis) }

        var fullMonths = (end.get(Calendar.YEAR) - start.get(Calendar.YEAR)) * 12 +
            (end.get(Calendar.MONTH) - start.get(Calendar.MONTH))

        val anchor = (start.clone() as Calendar).apply { add(Calendar.MONTH, fullMonths) }
        if (anchor.timeInMillis > end.timeInMillis) {
            fullMonths -= 1
            anchor.timeInMillis = start.timeInMillis
            anchor.add(Calendar.MONTH, fullMonths)
        }

        val nextAnchor = (start.clone() as Calendar).apply { add(Calendar.MONTH, fullMonths + 1) }
        val remDays = daysBetween(anchor.timeInMillis, end.timeInMillis)
        val periodDays = daysBetween(anchor.timeInMillis, nextAnchor.timeInMillis).coerceAtLeast(28L)

        val frac = BigDecimal(remDays).divide(BigDecimal(periodDays), 10, RoundingMode.HALF_UP)
        return BigDecimal(fullMonths).add(frac)
    }

    fun startOfMonth(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfMonth(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun rangeForPreset(preset: com.example.data.model.DateRangePreset, nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (preset) {
            com.example.data.model.DateRangePreset.THIS_MONTH ->
                startOfMonth(nowMillis) to endOfMonth(nowMillis)
            com.example.data.model.DateRangePreset.LAST_MONTH -> {
                cal.add(Calendar.MONTH, -1)
                startOfMonth(cal.timeInMillis) to endOfMonth(cal.timeInMillis)
            }
            com.example.data.model.DateRangePreset.LAST_3_MONTHS -> {
                cal.add(Calendar.MONTH, -2)
                startOfMonth(cal.timeInMillis) to endOfMonth(nowMillis)
            }
            com.example.data.model.DateRangePreset.THIS_YEAR -> {
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                startOfDay(cal.timeInMillis) to endOfDay(nowMillis)
            }
            com.example.data.model.DateRangePreset.LAST_YEAR -> {
                cal.add(Calendar.YEAR, -1)
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val start = startOfDay(cal.timeInMillis)
                cal.set(Calendar.MONTH, Calendar.DECEMBER)
                cal.set(Calendar.DAY_OF_MONTH, 31)
                start to endOfDay(cal.timeInMillis)
            }
            com.example.data.model.DateRangePreset.CUSTOM ->
                startOfMonth(nowMillis) to endOfDay(nowMillis)
        }
    }

    fun indianFinancialYearBounds(nowMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val fyStartYear = if (month >= Calendar.APRIL) year else year - 1
        val start = Calendar.getInstance().apply {
            set(fyStartYear, Calendar.APRIL, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = Calendar.getInstance().apply {
            set(fyStartYear + 1, Calendar.MARCH, 31, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
        return start to end
    }
}
