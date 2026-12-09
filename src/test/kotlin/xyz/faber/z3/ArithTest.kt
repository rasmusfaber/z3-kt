package xyz.faber.z3

import java.math.BigDecimal
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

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

    @Test fun `a whole real value reads as an Int and as a Long`() {
        z3 {
            val m = emptyModel()
            assertEquals(3, m.int(real.of(3)))
            assertEquals(-3, m.int(real.of(Rational(-6, 2))))
            assertEquals(4, m.int(real.of(BigDecimal("0.5")) * 8))
            assertEquals(1L shl 40, m.long(real.of(1L shl 40)))
            assertEquals(Int.MIN_VALUE, m.int(real.of(Int.MIN_VALUE))); assertEquals(Int.MAX_VALUE, m.int(real.of(Int.MAX_VALUE)))
            assertEquals(Long.MIN_VALUE, m.long(real.of(Long.MIN_VALUE))); assertEquals(Long.MAX_VALUE, m.long(real.of(Long.MAX_VALUE)))
        }
    }

    @Test fun `a fractional real value is refused with the term and the value`() {
        z3 {
            val p = real.list("p", 2)
            val s = solver()
            s.add(p[0] * 2 eq 3, p[1] eq 2)
            val m = s.solve().modelOrThrow()
            assertEquals("p_0 is 3/2, which is not a whole number.", assertFailsWith<ArithmeticException> { m.int(p[0]) }.message)
            assertEquals("p_0 is 3/2, which is not a whole number.", assertFailsWith<ArithmeticException> { m.long(p[0]) }.message)
            assertEquals("(+ p_0 p_1) is 7/2, which is not a whole number.", assertFailsWith<ArithmeticException> { m.int(p[0] + p[1]) }.message)
            assertEquals("(/ p_1 3.0) is 2/3, which is not a whole number.", assertFailsWith<ArithmeticException> { m.int(p[1] / 3) }.message)
            assertEquals("(/ p_1 3.0) is 2/3, which is not a whole number.", assertFailsWith<ArithmeticException> { m.long(p[1] / 3) }.message)
            assertEquals(2, m.int(p[1]))
            val long = (1..40).fold(p[0]) { sum, i -> sum + p[0] * i }         // a term of many lines is shown on one, cut
            val cut = assertFailsWith<ArithmeticException> { m.int(long) }.message.orEmpty()
            assertEquals(1, cut.lines().size, cut); assertTrue(cut.startsWith("(+ p_0 (* p_0 1"), cut)
            assertTrue(cut.endsWith("... is 2463/2, which is not a whole number."), cut)
            val bare: Symbolic<Rational> = Symbolic { model -> model[p[0]] }   // no term: it has a value and no name
            assertEquals("3/2 is not a whole number.", assertFailsWith<ArithmeticException> { m.int(bare) }.message)
            assertEquals("3/2 is not a whole number.", assertFailsWith<ArithmeticException> { m.long(bare) }.message)
        }
    }

    @Test fun `ints and longs read a list of real terms`() {
        z3 {
            val m = emptyModel()
            val whole = listOf(real.of(1), real.of(Rational(4, 2)))
            assertEquals(listOf(1, 2), m.ints(whole))
            assertEquals(listOf(1L, 2L), m.longs(whole))
            assertEquals(listOf(5, 6), m.ints(real.vecOf(5, 6).terms))
            assertEquals(listOf(1L shl 40), m.longs(setOf(real.of(1L shl 40))))
            assertFailsWith<ArithmeticException> { m.ints(whole + real.of(Rational(1, 2))) }
            assertFailsWith<ArithmeticException> { m.longs(whole + real.of(Rational(1, 2))) }
        }
    }

    @Test fun `a real value beyond the range is refused with the term and the value, never truncated`() {
        z3 {
            val far by real; val farther by real
            val s = solver()
            s.add(far eq (1L shl 40), farther eq BigInteger.TWO.pow(64) + BigInteger.ONE)   // truncated: 0 as an Int, 1 as a Long
            val m = s.solve().modelOrThrow()
            assertEquals("far is 1099511627776, which does not fit in an Int.", assertFailsWith<ArithmeticException> { m.int(far) }.message)
            assertEquals(1L shl 40, m.long(far))
            assertEquals("farther is 18446744073709551617, which does not fit in a Long.", assertFailsWith<ArithmeticException> { m.long(farther) }.message)
            assertFailsWith<ArithmeticException> { m.ints(listOf(far)) }
            assertFailsWith<ArithmeticException> { m.longs(listOf(farther)) }
            for (justOutside in listOf(1L shl 31, -(1L shl 31) - 1)) assertFailsWith<ArithmeticException> { m.int(real.of(justOutside)) }
            for (justOutside in listOf(BigInteger.TWO.pow(63), -BigInteger.TWO.pow(63) - BigInteger.ONE)) {
                assertFailsWith<ArithmeticException> { m.long(real.of(justOutside)) }
            }
            val bare: Symbolic<Rational> = Symbolic { model -> model[far] }
            assertEquals("1099511627776 does not fit in an Int.", assertFailsWith<ArithmeticException> { m.int(bare) }.message)
        }
    }

    @Test fun `an irrational real value is refused with the term named, never truncated`() {
        z3 {
            val diagonal by real
            val s = solver()
            s.add(diagonal * diagonal eq 2, diagonal gt 0)
            val m = s.solve().modelOrThrow()
            for (read in listOf<(RealTerm) -> Any>({ m.int(it) }, { m.long(it) }, { m.ints(listOf(it)) }, { m.longs(listOf(it)) })) {
                val e = assertFailsWith<ArithmeticException> { read(diagonal) }
                assertContains(e.message.orEmpty(), "diagonal: (root-obj ")   // the term, then the value as Z3 writes it
                assertContains(e.message.orEmpty(), "model.double")
            }
            val bare: Symbolic<Rational> = Symbolic { model -> model[diagonal] }   // no term: the value, and no name before it
            assertTrue(assertFailsWith<ArithmeticException> { m.int(bare) }.message.orEmpty().startsWith("(root-obj "))
            assertEquals(1.4142135623730951, m.double(diagonal), 1e-12)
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
