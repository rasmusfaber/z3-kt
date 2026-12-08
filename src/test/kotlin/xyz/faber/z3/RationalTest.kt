package xyz.faber.z3

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class RationalTest {
    @Test fun `rationals are normalised and convert exactly`() {
        assertEquals(Rational(1, 2), Rational(2, 4)); assertEquals(Rational(-1, 2), Rational(1, -2))
        assertEquals("1/2", Rational(2, 4).toString()); assertEquals("3", Rational(3).toString())
        assertFailsWith<IllegalArgumentException> { Rational(1, 0) }
        assertEquals(3, Rational(6, 2).toIntExact()); assertEquals(3L, Rational(6, 2).toLongExact())
        assertFailsWith<ArithmeticException> { Rational(3, 2).toIntExact() }
        assertEquals(1.5, Rational(3, 2).toDouble())
    }

    @Test fun `exact conversions throw for a fraction and out of range, toDouble is the nearest double, equality sees the denominator`() {
        assertFailsWith<ArithmeticException> { Rational(3, 2).toLongExact() }
        assertFailsWith<ArithmeticException> { Rational(1L shl 40).toIntExact() }
        assertFailsWith<ArithmeticException> { Rational(BigInteger.TWO.pow(70)).toLongExact() }
        assertEquals(1.0 / 3, Rational(1, 3).toDouble())
        assertNotEquals(Rational(1, 2), Rational(1, 3)); assertEquals(Rational(1, 2).hashCode(), Rational(2, 4).hashCode())
    }
}
