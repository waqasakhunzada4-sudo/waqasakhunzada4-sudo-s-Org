package com.example.util

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

object MoneyUtil {
    fun parse(raw: String?): BigDecimal {
        if (raw.isNullOrBlank()) return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        val cleaned = raw.trim().replace(",", "")
        return cleaned.toBigDecimalOrNull()?.setScale(2, RoundingMode.HALF_UP)
            ?: BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
    }

    fun toDbString(value: BigDecimal): String =
        value.setScale(2, RoundingMode.HALF_UP).toPlainString()

    fun add(a: String?, b: String?): String =
        toDbString(parse(a).add(parse(b)))

    fun subtractNonNegative(a: String?, b: String?): String {
        val res = parse(a).subtract(parse(b))
        return toDbString(if (res < BigDecimal.ZERO) BigDecimal.ZERO else res)
    }

    fun formatRs(raw: String?): String {
        val bd = parse(raw)
        val absBd = bd.abs()
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            minimumFractionDigits = if (absBd.stripTrailingZeros().scale() > 0) 2 else 0
            maximumFractionDigits = 2
        }
        val sign = if (bd < BigDecimal.ZERO) "-" else ""
        return "${sign}Rs. ${formatter.format(absBd)}"
    }

    fun isValidNonNegative(raw: String): Boolean {
        val bd = raw.trim().replace(",", "").toBigDecimalOrNull() ?: return false
        return bd >= BigDecimal.ZERO
    }
}
