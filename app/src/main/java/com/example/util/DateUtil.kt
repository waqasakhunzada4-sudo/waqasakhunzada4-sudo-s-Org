package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateUtil {
    private val isoDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val isoTimestampFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    private val displayTimeFormat: SimpleDateFormat
        get() = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)

    fun todayIso(): String = isoDateFormat.format(Date())

    fun nowIsoTimestamp(): String = isoTimestampFormat.format(Date())

    fun addDaysToIso(startIso: String, days: Int): String {
        val cal = Calendar.getInstance()
        val parsed = try {
            isoDateFormat.parse(startIso)
        } catch (_: Exception) {
            null
        }
        cal.time = parsed ?: Date()
        cal.add(Calendar.DAY_OF_YEAR, days)
        return isoDateFormat.format(cal.time)
    }

    fun startOfWeekIso(): String {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
        return isoDateFormat.format(cal.time)
    }

    fun startOfMonthIso(referenceIso: String? = null): String {
        val cal = Calendar.getInstance()
        if (!referenceIso.isNullOrBlank()) {
            try {
                isoDateFormat.parse(referenceIso.take(10))?.let { cal.time = it }
            } catch (_: Exception) {
            }
        }
        cal.set(Calendar.DAY_OF_MONTH, 1)
        return isoDateFormat.format(cal.time)
    }

    fun daysBetweenIsoDates(fromIso: String, toIso: String?): Int? {
        if (toIso.isNullOrBlank()) return null
        return try {
            val from = isoDateFormat.parse(fromIso.take(10)) ?: return null
            val target = isoDateFormat.parse(toIso.take(10)) ?: return null
            val diffMs = target.time - from.time
            (diffMs / (1000L * 60L * 60L * 24L)).toInt()
        } catch (_: Exception) {
            null
        }
    }

    fun daysBetweenTodayAnd(targetIso: String?): Int? =
        daysBetweenIsoDates(todayIso(), targetIso)

    fun isValidIsoDate(raw: String): Boolean {
        if (raw.trim().length != 10) return false
        return try {
            val fmt = isoDateFormat.apply { isLenient = false }
            fmt.parse(raw.trim()) != null
        } catch (_: Exception) {
            false
        }
    }

    fun formatIsoTimestampDisplay(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "-"
        return try {
            val parsed = isoTimestampFormat.parse(isoTimestamp) ?: return isoTimestamp.take(16).replace("T", " ")
            displayTimeFormat.format(parsed)
        } catch (_: Exception) {
            isoTimestamp.take(16).replace("T", " ")
        }
    }

    fun formatDisplayTimestamp(epochMs: Long): String =
        if (epochMs <= 0L) "" else displayTimeFormat.format(Date(epochMs))

    fun normalizePhone(raw: String): String =
        raw.filter { it.isDigit() }.let { digits ->
            when {
                digits.startsWith("92") && digits.length >= 12 -> "0" + digits.substring(2)
                digits.startsWith("0092") && digits.length >= 14 -> "0" + digits.substring(4)
                else -> digits
            }
        }

    fun billingMonthFromIso(dateOrTimestamp: String?): String {
        val raw = dateOrTimestamp?.trim().orEmpty()
        if (raw.length >= 7 && raw[4] == '-' &&
            raw.substring(0, 4).all { it.isDigit() } &&
            raw.substring(5, 7).all { it.isDigit() }
        ) {
            return raw.substring(0, 7)
        }
        return todayIso().take(7)
    }

    fun nextBillingMonth(billingMonth: String): String {
        return try {
            val parts = billingMonth.split("-")
            val year = parts[0].toInt()
            val month = parts[1].toInt()
            if (month >= 12) String.format(Locale.US, "%04d-01", year + 1)
            else String.format(Locale.US, "%04d-%02d", year, month + 1)
        } catch (_: Exception) {
            billingMonthFromIso(addDaysToIso(todayIso(), 31))
        }
    }

    fun formatBillingMonthDisplay(billingMonth: String): String {
        if (billingMonth.length < 7) return billingMonth
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val formatter = SimpleDateFormat("MMM yyyy", Locale.US)
            parser.parse(billingMonth.take(7))?.let { formatter.format(it) } ?: billingMonth
        } catch (_: Exception) {
            billingMonth
        }
    }

    fun parseIsoTimestampToEpochMs(raw: String?): Long? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.length == 10 && trimmed[4] == '-' && trimmed[7] == '-') {
            return try {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse("$trimmed 23:59:59")?.time
            } catch (_: Exception) {
                null
            }
        }

        // Normalize Postgres TIMESTAMPTZ such as 2026-12-31T23:59:59.123456+00:00 or ...Z
        var normalized = trimmed.replace(" ", "T")
        if (normalized.endsWith("Z", ignoreCase = true)) {
            normalized = normalized.dropLast(1) + "+0000"
        } else {
            val tzRegex = Regex("([+-])(\\d{2}):(\\d{2})$")
            normalized = tzRegex.replace(normalized) { m -> "${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}" }
            val tzHourOnly = Regex("([+-])(\\d{2})$")
            normalized = tzHourOnly.replace(normalized) { m -> "${m.groupValues[1]}${m.groupValues[2]}00" }
        }
        // Normalize fractional seconds to exactly 3 digits
        val fracRegex = Regex("\\.(\\d+)([+-]\\d{4})?$")
        normalized = fracRegex.replace(normalized) { m ->
            val ms = m.groupValues[1].take(3).padEnd(3, '0')
            val tz = m.groupValues[2].ifEmpty { "+0000" }
            ".$ms$tz"
        }

        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSZ",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mm:ss.SSS",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }
                val parsed = fmt.parse(normalized)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }
}
