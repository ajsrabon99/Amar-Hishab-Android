package com.ajyra.amarhishab

import com.ajyra.amarhishab.model.AccountType
import com.ajyra.amarhishab.model.SyncStatus
import com.ajyra.amarhishab.model.TransactionType
import com.ajyra.amarhishab.utils.MoneyMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyMathPrecisionTest {

    @Test
    fun `floating point drift cancels cleanly in poisha`() {
        val sum = MoneyMath.addBdt(100.10, 200.20)
        assertEquals(300.30, sum, 0.0)

        val residual = MoneyMath.subtractBdt(sum, 300.30)
        assertEquals(0.0, residual, 0.0)
        assertEquals(0L, MoneyMath.toPoisha(residual))
        assertFalse(MoneyMath.isPositive(residual))
        assertTrue(MoneyMath.isZeroOrNegative(residual))

        // Direct aggregate of items that trigger IEEE-754 error in naive Double math
        val agg = MoneyMath.sumBdt(listOf(100.10, 200.20, -300.30))
        assertEquals(0.0, agg, 0.0)
        assertEquals(0L, MoneyMath.toPoisha(agg))
    }

    @Test
    fun `half up rounding converts bdt to poisha and back accurately`() {
        assertEquals(1235L, MoneyMath.toPoisha(12.345))
        assertEquals(12.35, MoneyMath.toBdt(1235L), 0.0)

        assertEquals(1234L, MoneyMath.toPoisha(12.344))
        assertEquals(12.34, MoneyMath.toBdt(1234L), 0.0)

        assertEquals(-1235L, MoneyMath.toPoisha(-12.345))
        assertEquals(-12.35, MoneyMath.toBdt(-1235L), 0.0)

        // Negative zero normalizes cleanly to +0.0
        assertEquals(0L, MoneyMath.toPoisha(-0.0))
        assertEquals(0, MoneyMath.normalizeBdt(-0.0).compareTo(0.0))
    }

    @Test
    fun `non finite values and long overflow are handled safely`() {
        assertNull(MoneyMath.toPoishaOrNull(Double.NaN))
        assertNull(MoneyMath.toPoishaOrNull(Double.POSITIVE_INFINITY))
        assertNull(MoneyMath.toPoishaOrNull(Double.NEGATIVE_INFINITY))
        assertNull(MoneyMath.toPoishaOrNull(1e20))
        assertNull(MoneyMath.toPoishaOrNull(-1e20))

        assertEquals(0L, MoneyMath.toPoisha(Double.NaN))
        assertEquals(0L, MoneyMath.toPoisha(Double.POSITIVE_INFINITY))
        assertEquals(0L, MoneyMath.toPoisha(Double.NEGATIVE_INFINITY))
        assertEquals(0.0, MoneyMath.normalizeBdt(Double.NaN), 0.0)
        assertFalse(MoneyMath.equalsMoney(Double.NaN, Double.NaN))

        assertEquals(Long.MAX_VALUE, MoneyMath.toPoisha(1e20))
        assertEquals(Long.MIN_VALUE, MoneyMath.toPoisha(-1e20))

        assertEquals(Long.MAX_VALUE, MoneyMath.addPoisha(Long.MAX_VALUE, 500L))
        assertEquals(Long.MIN_VALUE, MoneyMath.addPoisha(Long.MIN_VALUE, -500L))
        assertEquals(Long.MIN_VALUE, MoneyMath.subtractPoisha(Long.MIN_VALUE, 500L))
        assertEquals(Long.MAX_VALUE, MoneyMath.subtractPoisha(10L, Long.MIN_VALUE))
    }

    @Test
    fun `enum parsing handles opening balance, local only, account nulls, and unknown types safely`() {
        assertEquals(TransactionType.OPENING_BALANCE, TransactionType.fromString("opening_balance"))
        assertEquals(TransactionType.OPENING_BALANCE, TransactionType.fromString("OPENING_BALANCE"))
        assertEquals(TransactionType.INCOME, TransactionType.fromString("income"))
        assertEquals(TransactionType.EXPENSE, TransactionType.fromString("EXPENSE"))
        assertEquals(TransactionType.TRANSFER, TransactionType.fromString("transfer"))

        // Unknown transaction types must NEVER silently become EXPENSE
        assertNull(TransactionType.fromStringOrNull("future_type"))
        assertNull(TransactionType.fromStringOrNull(""))
        assertEquals(TransactionType.UNKNOWN, TransactionType.fromString("future_type"))
        assertEquals(TransactionType.UNKNOWN, TransactionType.fromString("   "))

        assertEquals(SyncStatus.LOCAL_ONLY, SyncStatus.fromString("LOCAL_ONLY"))
        assertEquals(SyncStatus.LOCAL_ONLY, SyncStatus.fromString("local_only"))
        assertNull(SyncStatus.fromStringOrNull("unknown_sync"))

        assertEquals(AccountType.BKASH, AccountType.fromCodeOrNull("bkash"))
        assertEquals(AccountType.BANK, AccountType.fromCodeOrNull("BANK"))
        assertNull(AccountType.fromCodeOrNull("ALL"))
        assertNull(AccountType.fromCodeOrNull("unknown_wallet"))
    }
}
