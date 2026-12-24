package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object Formatters {
    private val idLocale = Locale.forLanguageTag("id-ID")

    private val indonesianMonths = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember",
    )

    private val shortMonths = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des",
    )

    fun formatRupiah(amount: Long, compact: Boolean = false): String {
        val negative = amount < 0
        val absVal = abs(amount)
        val formatted = if (compact && absVal >= 1_000_000L) {
            val millions = absVal / 1_000_000.0
            val df = DecimalFormat("#,##0.#", DecimalFormatSymbols(idLocale))
            "Rp${df.format(millions)} jt"
        } else {
            val symbols = DecimalFormatSymbols(idLocale).apply {
                groupingSeparator = '.'
                decimalSeparator = ','
            }
            val df = DecimalFormat("#,###", symbols)
            "Rp${df.format(absVal)}"
        }
        return if (negative) "-$formatted" else formatted
    }

    fun formatSignedRupiah(amount: Long, isIncome: Boolean): String {
        val prefix = if (isIncome) "+" else "−"
        return "$prefix${formatRupiah(abs(amount))}"
    }

    fun formatPercent(value: Double): String {
        val df = DecimalFormat("0.#", DecimalFormatSymbols(idLocale))
        return "${df.format(value)}%"
    }

    fun periodKey(year: Int, month1Based: Int): String =
        String.format(Locale.US, "%04d-%02d", year, month1Based.coerceIn(1, 12))

    fun periodKeyFromMillis(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return periodKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun currentPeriodKey(): String = periodKeyFromMillis(System.currentTimeMillis())

    fun parsePeriod(periodKey: String): Pair<Int, Int> {
        val parts = periodKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 12)
            ?: (Calendar.getInstance().get(Calendar.MONTH) + 1)
        return year to month
    }

    fun previousPeriodKey(periodKey: String): String {
        val (year, month) = parsePeriod(periodKey)
        return if (month == 1) periodKey(year - 1, 12) else periodKey(year, month - 1)
    }

    fun nextPeriodKey(periodKey: String): String {
        val (year, month) = parsePeriod(periodKey)
        return if (month == 12) periodKey(year + 1, 1) else periodKey(year, month + 1)
    }

    fun formatPeriodLabel(periodKey: String): String {
        val (year, month) = parsePeriod(periodKey)
        return "${indonesianMonths[(month - 1).coerceIn(0, 11)]} $year"
    }

    fun formatShortPeriodLabel(periodKey: String): String {
        val (year, month) = parsePeriod(periodKey)
        return "${shortMonths[(month - 1).coerceIn(0, 11)]} $year"
    }

    fun formatDate(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = shortMonths[cal.get(Calendar.MONTH)]
        val year = cal.get(Calendar.YEAR)
        return "$day $month $year"
    }

    fun formatDateTimeWithZone(millis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", idLocale)
        val tz = TimeZone.getDefault().getDisplayName(false, TimeZone.SHORT, idLocale)
        return "${sdf.format(Date(millis))} $tz"
    }

    fun formatIsoDate(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    fun parseIsoDateOrNull(raw: String): Long? {
        val cleaned = raw.trim()
        val formats = listOf(
            "yyyy-MM-dd",
            "dd/MM/yyyy",
            "dd-MM-yyyy",
            "yyyy/MM/dd",
            "MM/dd/yyyy",
        )
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val date = sdf.parse(cleaned)
                if (date != null) {
                    val cal = Calendar.getInstance().apply {
                        time = date
                        set(Calendar.HOUR_OF_DAY, 12)
                        set(Calendar.MINUTE, 0)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    return cal.timeInMillis
                }
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return null
    }

    fun parseRupiahDigits(raw: String): Long? {
        val digits = raw.replace(Regex("[^0-9]"), "")
        return digits.toLongOrNull()
    }

    fun dayStartMillis(year: Int, month1Based: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month1Based - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    /**
     * Material 3 DatePicker returns UTC midnight (00:00:00 UTC). Convert using UTC fields
     * so negative UTC offsets never shift the selected date backward by 1 day.
     */
    fun utcDatePickerMillisToLocalNoon(utcMillis: Long): Long {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        return dayStartMillis(
            year = utcCal.get(Calendar.YEAR),
            month1Based = utcCal.get(Calendar.MONTH) + 1,
            day = utcCal.get(Calendar.DAY_OF_MONTH),
        )
    }

    /**
     * Converts a local timestamp to UTC midnight of the same local calendar date
     * for Material 3 DatePicker's initialSelectedDateMillis.
     */
    fun localMillisToUtcDatePickerMillis(localMillis: Long): Long {
        val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(Calendar.YEAR, localCal.get(Calendar.YEAR))
            set(Calendar.MONTH, localCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, localCal.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }
}
