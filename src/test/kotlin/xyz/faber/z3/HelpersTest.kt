package xyz.faber.z3

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HelpersTest {
    @Test fun `ite, equal and distinct`() {
        z3 {
            val m = emptyModel()
            for (c in listOf(false, true)) {
                assertEquals(if (c) 1 else 2, m.int(ite(bool.of(c), int.of(1), int.of(2))))
                assertEquals(if (c) 1 else 2, m.int(ite(bool.of(c), int.of(1), 2))); assertEquals(if (c) 1 else 2, m.int(ite(bool.of(c), 1, int.of(2))))
                assertEquals(if (c) 1.toByte() else 2.toByte(), m[ite(bool.of(c), int8.of(1), 2.toByte())])
                assertEquals(if (c) 1.toByte() else 2.toByte(), m[ite(bool.of(c), 1.toByte(), int8.of(2))])
            }
            assertEquals(true, m[equal(int.of(3), int.of(3))]); assertEquals(false, m[equal(int.of(3), int.of(4))])
            assertEquals(true, m[distinct(int.of(1), int.of(2), int.of(3))]); assertEquals(false, m[distinct(int.of(1), int.of(2), int.of(1))])
        }
    }

    @Test fun `generic helpers check sorts when the line runs`() {
        z3 {
            val x by int; val r by real; val p by bool; val c by bool
            val mixed: List<Term<*>> = listOf(x, r)
            assertFailsWith<IllegalArgumentException> { ite(c, mixed[0], mixed[1]) }
            assertFailsWith<IllegalArgumentException> { equal(x, p) }
            assertFailsWith<IllegalArgumentException> { distinct(x, p) }
            assertFailsWith<IllegalArgumentException> { equal(int8("a"), int16("b")) }
            assertFailsWith<IllegalArgumentException> { ite(c, sbits(12)("s"), ubits(12)("u")) }
        }
    }

    @Test fun `n-ary helpers, including the empty cases`() {
        z3 {
            val m = emptyModel()
            assertEquals(true, m[allOf(emptyList())]); assertEquals(false, m[anyOf(emptyList())]); assertEquals(true, m[distinct(emptyList())])
            assertEquals(0, m.int(emptyList<IntTerm>().sum())); assertEquals(Rational(0), m[emptyList<RealTerm>().sum()])
            assertEquals(0, m.int(countTrue(emptyList()))); assertEquals(true, m[atMost(0, emptyList())])
            assertEquals(7, m.int(listOf(int.of(7)).sum())); assertEquals(6, m.int(listOf(int.of(1), int.of(2), int.of(3)).sum()))
            assertEquals(true, m[allOf(listOf(bool.of(true)))]); assertEquals(false, m[anyOf(listOf(bool.of(false)))])
            assertEquals(true, m[distinct(listOf(int.of(1)))]); assertEquals(true, m[atMost(1, listOf(bool.of(true)))])
            assertEquals(3, listOf(1, 2).sum())                                  // the stdlib sum still resolves inside the block
            for (bits in 0..7) {
                val bs = List(3) { bool.of((bits shr it and 1) == 1) }
                val n = Integer.bitCount(bits)
                assertEquals(n == 3, m[allOf(bs)]); assertEquals(n > 0, m[anyOf(bs)])
                assertEquals(n == 3, m[allOf(bs[0], bs[1], bs[2])]); assertEquals(n > 0, m[anyOf(bs[0], bs[1], bs[2])])
                assertEquals(n <= 1, m[atMost(1, bs)]); assertEquals(n >= 2, m[atLeast(2, bs)]); assertEquals(n == 2, m[exactly(2, bs)])
                assertEquals(n, m.int(countTrue(bs)))
            }
        }
    }

    @Test fun `abs, min and max for integers and reals`() {
        z3 {
            val m = emptyModel()
            for (a in listOf(-7, 0, 7)) for (b in listOf(-2, 0, 2)) {
                assertEquals(Math.abs(a), m.int(abs(int.of(a)))); assertEquals(minOf(a, b), m.int(min(int.of(a), int.of(b)))); assertEquals(maxOf(a, b), m.int(max(int.of(a), int.of(b))))
                assertEquals(Rational(maxOf(a, b).toLong()), m[max(real.of(a), real.of(b))])
            }
        }
    }

    @Test fun `the generic helpers name the real fault for terms of two Z3s`() {
        val escaped = z3 { int("e") }
        val other = Z3()
        try {
            z3 {
                val x by int; val c by bool
                for (foreign in listOf(other.int("f"), escaped)) {               // of an open Z3, and of a closed one
                    val e = assertFailsWith<IllegalArgumentException> { equal(x, foreign) }
                    assertContains(e.message.orEmpty(), "different Z3s")
                    assertFailsWith<IllegalArgumentException> { ite(c, x, foreign) }
                    assertFailsWith<IllegalArgumentException> { distinct(x, foreign) }
                }
            }
        } finally { other.close() }
    }

    @Test fun `a sum of several reals`() {
        z3 {
            assertEquals(Rational(7), emptyModel()[listOf(real.of(1), real.of(2), real.of(4)).sum()])   // neither their product nor their difference
        }
    }

    @Test fun `ite takes a literal branch on an odd-width term`() {
        z3 {
            val m = emptyModel()
            for (c in listOf(false, true)) {
                val expected = BigInteger.valueOf(if (c) 1L else 2L)
                assertEquals(expected, m[ite(bool.of(c), sbits(12).lit(1), 2)]); assertEquals(expected, m[ite(bool.of(c), 1, ubits(12).lit(2))])
            }
        }
    }

    @Test fun `atLeast and exactly over an empty collection`() {
        z3 {
            val m = emptyModel()
            assertEquals(true, m[atLeast(0, emptyList())]); assertEquals(false, m[atLeast(1, emptyList())])
            assertEquals(true, m[exactly(0, emptyList())]); assertEquals(false, m[exactly(1, emptyList())])
        }
    }

    @Test fun `a literal branch of ite is range checked, and distinct sees signedness`() {
        z3 {
            assertFailsWith<IllegalArgumentException> { ite(bool.of(false), 5000, sbits(12).lit(5)) }   // 12 signed bits hold -2048..2047
            assertFailsWith<IllegalArgumentException> { distinct(sbits(8)("d1"), ubits(8)("d2")) }
        }
    }
}
