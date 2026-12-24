package com.ajyra.amarhishab.utils

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Exact monetary arithmetic utility using integer poisha (1 BDT = 100 poisha).
 * Eliminates IEEE-754 floating-point drift while keeping Double DB/DTO compatibility.
 */
object MoneyMath {

    private const val SCALE = 2
    private val POISHA_MULTIPLIER = BigDecimal(100)
    private val MAX_LONG_BD = BigDecimal.valueOf(Long.MAX_VALUE)
    private val MIN_LONG_BD = BigDecimal.valueOf(Long.MIN_VALUE)

    /**
     * Converts a BDT Double to integer poisha using BigDecimal and HALF_UP rounding.
     * Returns null if [bdt] is non-finite (NaN / Infinite) or overflows Long bounds.
     */
    fun toPoishaOrNull(bdt: Double): Long? {
        if (!bdt.isFinite()) return null
        val scaled = BigDecimal.valueOf(bdt)
            .multiply(POISHA_MULTIPLIER)
            .setScale(0, RoundingMode.HALF_UP)
        if (scaled > MAX_LONG_BD || scaled < MIN_LONG_BD) return null
        return scaled.longValueExact()
    }

    /**
     * Converts a BDT Double to integer poisha safely.
     * Non-finite inputs (NaN / Infinite) return 0L; extreme magnitudes saturate to Long bounds.
     */
    fun toPoisha(bdt: Double): Long {
        if (!bdt.isFinite()) return 0L
        val scaled = BigDecimal.valueOf(bdt)
            .multiply(POISHA_MULTIPLIER)
            .setScale(0, RoundingMode.HALF_UP)
        return when {
            scaled >= MAX_LONG_BD -> Long.MAX_VALUE
            scaled <= MIN_LONG_BD -> Long.MIN_VALUE
            else -> scaled.longValueExact()
        }
    }

    /**
     * Converts exact integer poisha back into a BDT Double with 2-decimal precision.
     */
    fun toBdt(poisha: Long): Double {
        if (poisha == 0L) return 0.0
        return BigDecimal.valueOf(poisha, SCALE).toDouble()
    }

    /**
     * Normalizes a Double BDT value through poisha rounding (non-finite -> 0.0, -0.0 -> 0.0).
     */
    fun normalizeBdt(bdt: Double): Double {
        if (!bdt.isFinite()) return 0.0
        return toBdt(toPoisha(bdt))
    }

    /**
     * Overflow-safe poisha addition (saturates at Long.MAX_VALUE / Long.MIN_VALUE).
     */
    fun addPoisha(a: Long, b: Long): Long {
        if (b > 0 && a > Long.MAX_VALUE - b) return Long.MAX_VALUE
        if (b < 0 && a < Long.MIN_VALUE - b) return Long.MIN_VALUE
        return a + b
    }

    /**
     * Overflow-safe poisha subtraction (saturates at Long.MAX_VALUE / Long.MIN_VALUE).
     */
    fun subtractPoisha(a: Long, b: Long): Long {
        if (b == Long.MIN_VALUE) {
            return if (a >= 0) Long.MAX_VALUE else addPoisha(a, Long.MAX_VALUE).let { addPoisha(it, 1L) }
        }
        return addPoisha(a, -b)
    }

    /**
     * Sums a collection of BDT Double amounts strictly via poisha without floating-point accumulation.
     */
    fun sumToPoisha(amounts: Iterable<Double>): Long {
        var total = 0L
        for (amount in amounts) {
            total = addPoisha(total, toPoisha(amount))
        }
        return total
    }

    fun sumBdt(amounts: Iterable<Double>): Double = toBdt(sumToPoisha(amounts))

    fun addBdt(a: Double, b: Double): Double = toBdt(addPoisha(toPoisha(a), toPoisha(b)))

    fun subtractBdt(a: Double, b: Double): Double = toBdt(subtractPoisha(toPoisha(a), toPoisha(b)))

    fun equalsMoney(a: Double, b: Double): Boolean {
        if (!a.isFinite() || !b.isFinite()) return false
        return toPoisha(a) == toPoisha(b)
    }

    fun isPositive(amount: Double): Boolean = toPoisha(amount) > 0L

    fun isZeroOrNegative(amount: Double): Boolean = toPoisha(amount) <= 0L

    fun compareMoney(a: Double, b: Double): Int = toPoisha(a).compareTo(toPoisha(b))
}
