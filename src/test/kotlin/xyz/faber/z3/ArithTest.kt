package xyz.faber.z3

import java.math.BigDecimal
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ArithTest {
    @Test fun `conversions between sorts are explicit and exact`() {
        z3 {
            val m = emptyModel()
            assertEquals(Rational(3), m[int.of(3).toReal()])
            assertEquals(-2, m.int(real.of(BigDecimal("-1.5")).floor()))
            assertEquals(1, m.int(bool.of(true).toInt())); assertEquals(0, m.int(bool.of(false).toInt()))
            assertEquals(Rational(1, 10), m[real.of(BigDecimal("0.1"))])
            assertEquals(true, m[real.of(Rational(1, 3)) * 3 eq 1])
            assertEquals(0.5, m.double(real.of(1) / 2))
        }
    }

    @Test fun `a number that is not exact for the sort throws at that line`() {
        z3 {
            val x by int; val r by real
            val fraction: Number = 1.5                                       // a Double behind a Number: only catchable at run time
            assertFailsWith<IllegalArgumentException> { x + fraction }
            assertFailsWith<IllegalArgumentException> { r + fraction }
            assertFailsWith<IllegalArgumentException> { x + BigDecimal("1.5") }
            assertEquals(3, emptyModel().int(int.of(BigDecimal("3.0"))))
            assertFailsWith<IllegalArgumentException> { int.wrap(ctx.mkReal(1)) }   // wrap checks the sort
            assertFailsWith<IllegalArgumentException> { real.wrap(ctx.mkInt(1)) }
        }
    }

    @Test fun `wrap rejects an expression of another Z3, and its message says so`() {
        z3 {
            Z3().use { other ->
                val e = assertFailsWith<IllegalArgumentException> { int.wrap(other.ctx.mkInt(1)) }   // sort Int on both sides
                assertContains(e.message.orEmpty(), "another Z3")
            }
        }
    }

    @Test fun `large values are exact, and narrowing reads throw instead of truncating`() {
        z3 {
            val m = emptyModel()
            val big = BigInteger.TWO.pow(100)
            assertEquals(big, m[int.of(big)])
            assertEquals(Long.MIN_VALUE, m.long(int.of(Long.MIN_VALUE)))
            assertFailsWith<ArithmeticException> { m.long(int.of(big)) }
            assertFailsWith<ArithmeticException> { m.int(int.of(1L shl 40)) }
            assertEquals(listOf(1, 2), m.ints(listOf(int.of(1), int.of(2))))
            assertEquals(listOf(1L, 2L), m.longs(listOf(int.of(1), int.of(2))))
        }
    }

    @Test fun `a fractional real value is refused with the term and the value`() {
        z3 {
            val p = real.list("p", 1)
            val s = solver()
            s.add(p[0] * 2 eq 3)
            val m = s.solve().modelOrThrow()
            assertEquals("p_0 is 3/2, which is not a whole number.", assertFailsWith<ArithmeticException> { m.int(p[0]) }.message)
        }
    }

    @Test fun `a real value beyond the range is refused, never truncated`() {
        z3 {
            val m = emptyModel()
            assertFailsWith<ArithmeticException> { m.int(real.of(1L shl 31)) }
            assertFailsWith<ArithmeticException> { m.long(real.of(BigInteger.TWO.pow(63))) }
        }
    }

    @Test fun `the same name under another sort is rejected`() {
        z3 {
            val p by bool
            val e = assertFailsWith<IllegalArgumentException> { int(p.toString()) }
            assertContains(e.message.orEmpty(), "fresh()")
        }
    }
}
