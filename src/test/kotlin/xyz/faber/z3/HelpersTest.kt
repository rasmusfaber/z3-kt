package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HelpersTest {
    @Test fun `ite picks its branch, whichever branch is the literal`() {
        z3 {
            val m = emptyModel()
            for (c in listOf(false, true)) {
                val p = bool.of(c); val expected = if (c) 1 else 2; val picked = if (c) Colour.GREEN else Colour.RED
                assertEquals(expected, m.int(ite(p, int.of(1), 2))); assertEquals(expected, m.int(ite(p, 1, int.of(2))))
                assertEquals(expected.toByte(), m[ite(p, int8.of(1), 2.toByte())]); assertEquals(expected.toByte(), m[ite(p, 1.toByte(), int8.of(2))])
                assertEquals(expected, m.int(ite(p, sbits(12).lit(1), 2))); assertEquals(expected, m.int(ite(p, 1, ubits(12).lit(2))))
                // These two are also where a Kotlin enum constant becomes Z3's and is read back.
                assertEquals(picked, m[ite(p, enumOf<Colour>().of(Colour.GREEN), Colour.RED)])
                assertEquals(picked, m[ite(p, Colour.GREEN, enumOf<Colour>().of(Colour.RED))])
            }
        }
    }

    @Test fun `generic helpers refuse what Z3 would convert in silence`() {
        z3 {
            val x by int; val r by real; val p by bool; val c by bool
            val mixed: List<Term<*>> = listOf(x, r)
            assertFailsWith<IllegalArgumentException> { ite(c, mixed[1], mixed[0]) }   // Z3: (ite c r (to_real x))
            assertFailsWith<IllegalArgumentException> { equal(x, p) }                  // Z3: (= x (ite p 1 0))
            assertFailsWith<IllegalArgumentException> { distinct(x, p) }
            assertFailsWith<IllegalArgumentException> { ite(c, sbits(12)("s"), ubits(12)("u")) }   // Z3 knows nothing of signedness
        }
    }

    @Test fun `n-ary helpers agree with Kotlin on every assignment of three booleans`() {
        z3 {
            val m = emptyModel()
            for (bits in 0..7) {
                val bs = List(3) { bool.of((bits shr it and 1) == 1) }
                val n = Integer.bitCount(bits)
                assertEquals(n == 3, m[allOf(bs)]); assertEquals(n > 0, m[anyOf(bs)])
                assertEquals(n == 3, m[allOf(bs[0], bs[1], bs[2])]); assertEquals(n > 0, m[anyOf(bs[0], bs[1], bs[2])])
                assertEquals(n <= 1, m[atMost(1, bs)]); assertEquals(n >= 2, m[atLeast(2, bs)]); assertEquals(n == 2, m[exactly(2, bs)])
                assertEquals(n, m.int(countTrue(bs)))
            }
            assertEquals(false, m[distinct(int.of(1), int.of(2), int.of(1))])   // only the first and the last are equal
        }
    }

    @Test fun `abs, min and max`() {
        z3 {
            val m = emptyModel()
            for (a in listOf(-7, 0, 7)) for (b in listOf(-2, 0, 2)) {
                assertEquals(Math.abs(a), m.int(abs(int.of(a))))
                assertEquals(minOf(a, b), m.int(min(int.of(a), int.of(b)))); assertEquals(maxOf(a, b), m.int(max(int.of(a), int.of(b))))
            }
        }
    }
}
