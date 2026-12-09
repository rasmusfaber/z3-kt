package xyz.faber.z3

import com.microsoft.z3.Z3Exception
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

class VecTest {
    @Test fun `plus, minus and unary minus work coordinate by coordinate`() {
        z3 {
            val m = emptyModel()
            val a = int.vecOf(1, -2, 3); val b = int.vecOf(10, 20, 30)
            assertEquals(listOf(11, 18, 33), m.ints((a + b).terms))
            assertEquals(listOf(-9, -22, -27), m.ints((a - b).terms))
            assertEquals(listOf(-1, 2, -3), m.ints((-a).terms))
            val r = real.vecOf(1, BigDecimal("0.5")); val q = real.vecOf(2, BigDecimal("0.25"))
            assertEquals(listOf(Rational(3), Rational(3, 4)), m[r + q])
            assertEquals(listOf(Rational(-1), Rational(1, 4)), m[r - q])
            assertEquals(listOf(Rational(-1), Rational(-1, 2)), m[-r])
        }
    }

    @Test fun `a vector times a number and times a term, on either side`() {
        z3 {
            val m = emptyModel()
            val a = int.vecOf(1, -2, 3); val four = int.of(4)
            for (scaled in listOf(a * 4, 4 * a, a * 4L, BigInteger.valueOf(4) * a, a * four, four * a)) {
                assertEquals(listOf(4, -8, 12), m.ints(scaled.terms))
            }
            val r = real.vecOf(1, -3); val half = real.of(Rational(1, 2))
            for (scaled in listOf(r * BigDecimal("0.5"), BigDecimal("0.5") * r, r * half, half * r)) {
                assertEquals(listOf(Rational(1, 2), Rational(-3, 2)), m[scaled])
            }
            // The scalar stays on the side it was written on, as it does for a single term.
            val p = int.vec("p", 2); val t by int
            assertEquals(listOf(p[0] * 2, p[1] * 2), (p * 2).terms); assertEquals(listOf(2 * p[0], 2 * p[1]), (2 * p).terms)
            assertEquals(listOf(p[0] * t, p[1] * t), (p * t).terms); assertEquals(listOf(t * p[0], t * p[1]), (t * p).terms)
        }
    }

    @Test fun `eq holds when every coordinate is equal, neq when one differs`() {
        z3 {
            val m = emptyModel()
            val a = int.vecOf(1, 2, 3)
            for (b in listOf(int.vecOf(1, 2, 3), int.vecOf(0, 2, 3), int.vecOf(1, 0, 3), int.vecOf(1, 2, 0), int.vecOf(0, 0, 0))) {
                val same = m[b] == m[a]
                assertEquals(same, m[a eq b]); assertEquals(!same, m[a neq b])
            }
            assertEquals(true, m[real.vecOf(1, 2) eq real.vecOf(1, 2)]); assertEquals(true, m[real.vecOf(1, 2) neq real.vecOf(1, 3)])
        }
        z3 {
            val s = solver(); val a = int.vec("a", 3); val b = int.vec("b", 3)
            s.add(a[0] eq b[0], a[1] eq b[1], a neq b)                        // two coordinates agree, so the third must differ
            val m = s.solve().modelOrThrow()
            assertNotEquals(m[a], m[b]); assertNotEquals(m[a[2]], m[b[2]])
            s.add(a eq b)
            assertIs<Unsat>(s.solve())
        }
        z3 {
            val s = solver(); val a = real.vec("a", 2); val b = real.vec("b", 2)
            s.add(a eq b, a[0] eq 1, b[1] eq 2)
            val m = s.solve().modelOrThrow()
            assertEquals(listOf(Rational(1), Rational(2)), m[a]); assertEquals(m[a], m[b])
        }
    }

    @Test fun `constants enter through vecOf`() {
        z3 {
            val s = solver(); val p = int.vec("p", 3); val r = real.vec("r", 2)
            s.add(p eq int.vecOf(1, 2, 3), r eq real.vecOf(1, 2))
            val m = s.solve().modelOrThrow()
            assertEquals(listOf(1, 2, 3), m.ints(p.terms))
            assertEquals(listOf(Rational(1), Rational(2)), m[r])
            assertEquals(listOf(7), m.ints(int.vecOf(7).terms))                 // one coordinate is a vector too
            assertEquals(listOf(1, 2, 3), m.ints(int.vecOf(1, 2L, BigInteger.valueOf(3)).terms))
            assertEquals(listOf(Rational(1, 10), Rational(2)), m[real.vecOf(BigDecimal("0.1"), 2)])
        }
    }

    @Test fun `vec declares name_0 to name_n-1 as list does`() {
        z3 {
            val p = int.vec("p", 3)
            assertEquals(3, p.size)
            assertEquals(listOf("p_0", "p_1", "p_2"), p.terms.map { it.toString() })
            assertEquals(p.terms[1], p[1])
            assertFailsWith<IndexOutOfBoundsException> { p[3] }
            val e = assertFailsWith<IllegalArgumentException> { int("p_0") }
            assertContains(e.message.orEmpty(), "already declared")
            assertFailsWith<IllegalArgumentException> { real.vec("p", 3) }      // the same names under another sort
            assertEquals(listOf("q_0", "q_1"), real.vec("q", 2).terms.map { it.toString() })
        }
    }

    @Test fun `a vector reads back as the list of its values, and a list of vectors as a list of lists`() {
        z3 {
            val s = solver(); val p = int.vec("p", 2); val q = int.vec("q", 2); val r = real.vec("r", 2)
            s.add(p eq int.vecOf(1, 2), q eq p + p, r * 2 eq real.vecOf(1, 3))
            val m = s.solve().modelOrThrow()
            val ofP: List<BigInteger> = m[p]
            val ofR: List<Rational> = m[r]
            val ofBoth: List<List<BigInteger>> = m[listOf(p, q)]
            assertEquals(listOf(BigInteger.ONE, BigInteger.TWO), ofP)
            assertEquals(listOf(Rational(1, 2), Rational(3, 2)), ofR)
            assertEquals(listOf(ofP, listOf(BigInteger.TWO, BigInteger.valueOf(4))), ofBoth)
            assertEquals(ofP, p.read(m))
            assertEquals(listOf(1, 2), m.ints(p.terms)); assertEquals(3, m.int(p.terms.sum()))   // a list function, through terms
        }
    }

    @Test fun `lengths that differ are refused on the line, with both lengths in the message`() {
        z3 {
            val a = int.vec("a", 2); val b = int.vec("b", 3)
            val refused = listOf(
                assertFailsWith<IllegalArgumentException> { a + b }, assertFailsWith<IllegalArgumentException> { a - b },
                assertFailsWith<IllegalArgumentException> { a eq b }, assertFailsWith<IllegalArgumentException> { a neq b },
            )
            for (e in refused) assertContains(e.message.orEmpty(), "2 and 3 coordinates")
            assertContains(assertFailsWith<IllegalArgumentException> { b eq a }.message.orEmpty(), "3 and 2 coordinates")
            assertFailsWith<IllegalArgumentException> { real.vec("r", 1) + real.vecOf(1, 2) }
        }
    }

    @Test fun `an empty vector is refused where it is made`() {
        z3 {
            val e = assertFailsWith<IllegalArgumentException> { int.vec("e", 0) }
            assertContains(e.message.orEmpty(), "at least one coordinate")
            assertFailsWith<IllegalArgumentException> { real.vec("f", 0) }
            for (n in listOf(0, -1)) {                                           // the number asked for is in the message
                val refused = assertFailsWith<IllegalArgumentException> { int.vec("g", n) }.message.orEmpty()
                assertContains(refused, "at least one coordinate"); assertContains(refused, "\"g\""); assertContains(refused, "$n coordinates")
            }
            assertEquals("g_0", int("g_0").toString())                           // and nothing was declared
            assertFailsWith<IllegalArgumentException> { TermVec(emptyList<IntTerm>()) }
            val coordinates = mutableListOf(int.of(1))
            val v = TermVec(coordinates)
            coordinates.clear()                                                  // nor does a vector become empty later
            assertEquals(1, v.size)
        }
    }

    @Test fun `a Double in vecOf is refused when the line runs`() {
        z3 {
            assertFailsWith<IllegalArgumentException> { int.vecOf(1, 2.0) }
            assertFailsWith<IllegalArgumentException> { real.vecOf(0.5, 2) }
            assertFailsWith<IllegalArgumentException> { real.vecOf(1, 0.5f) }
            assertFailsWith<IllegalArgumentException> { int.vecOf(1, BigDecimal("1.5")) }   // exact, but not whole
        }
    }

    @Test fun `equality is structural and toString prints the terms`() {
        z3 {
            val p = int.vec("p", 2); val q = int.vec("q", 2)
            assertEquals("[p_0, p_1]", p.toString())
            assertEquals("[(+ p_0 q_0), (+ p_1 q_1)]", (p + q).toString())
            assertEquals(TermVec(listOf(p[0], p[1])), p)
            assertEquals(p + q, p + q); assertEquals((p + q).hashCode(), (p + q).hashCode())
            assertNotEquals(p + q, q + p)                                        // the same values, another expression
            assertNotEquals(p, q)
            assertEquals(1, hashMapOf((p + q) to 1)[p + q])
            assertNotEquals<Any>(p, p.terms)                                     // a vector is not the list of its terms
        }
    }

    @Test fun `named gives the by form`() {
        z3 {
            val p by named { real.vec(it, 2) }
            assertEquals("[p_0, p_1]", p.toString())
            assertEquals(p, p)                                                   // made once, not on every read of the property
            assertFailsWith<IllegalArgumentException> { real("p_1") }
        }
    }

    @Test fun `a vector that escaped a closed Z3 throws in every operator instead of ending the JVM`() {
        val escaped = z3 { int.vec("e", 2) }
        val t = escaped[0]
        assertFailsWith<Z3Exception> { escaped + escaped }
        assertFailsWith<Z3Exception> { escaped - escaped }
        assertFailsWith<Z3Exception> { -escaped }
        assertFailsWith<Z3Exception> { escaped * 2 }
        assertFailsWith<Z3Exception> { 2 * escaped }
        assertFailsWith<Z3Exception> { escaped * t }
        assertFailsWith<Z3Exception> { t * escaped }
        assertFailsWith<Z3Exception> { escaped eq escaped }
        assertFailsWith<Z3Exception> { escaped neq escaped }
        assertFailsWith<Z3Exception> { escaped.toString() }
        z3 {
            // Beside a vector of an open Z3 it is a foreign vector like any other.
            val v = int.vec("v", 2); val x by int
            assertFailsWith<IllegalArgumentException> { v + escaped }
            assertFailsWith<IllegalArgumentException> { escaped + v }
            assertFailsWith<IllegalArgumentException> { v - escaped }
            assertFailsWith<IllegalArgumentException> { v eq escaped }
            assertFailsWith<IllegalArgumentException> { escaped eq v }
            assertFailsWith<IllegalArgumentException> { v neq escaped }
            assertFailsWith<IllegalArgumentException> { v * t }
            assertFailsWith<IllegalArgumentException> { t * v }
            assertFailsWith<IllegalArgumentException> { escaped * x }
            assertFailsWith<IllegalArgumentException> { x * escaped }
            assertFailsWith<IllegalArgumentException> { TermVec(listOf(x, t)) }
            assertFailsWith<IllegalArgumentException> { emptyModel()[escaped] }
            assertFailsWith<IllegalArgumentException> { escaped.read(emptyModel()) }
        }
    }

    @Test fun `vectors of two Z3s are refused by the library's own check`() {
        val other = Z3()
        try {
            z3 {
                val v = int.vec("v", 2); val x by int
                val foreign = other.int.vec("f", 2); val y = other.int("y")
                val refused = listOf(
                    assertFailsWith<IllegalArgumentException> { v + foreign }, assertFailsWith<IllegalArgumentException> { foreign + v },
                    assertFailsWith<IllegalArgumentException> { v - foreign },
                    assertFailsWith<IllegalArgumentException> { v eq foreign }, assertFailsWith<IllegalArgumentException> { v neq foreign },
                    assertFailsWith<IllegalArgumentException> { v * y }, assertFailsWith<IllegalArgumentException> { y * v },
                    assertFailsWith<IllegalArgumentException> { TermVec(listOf(x, y)) },   // one vector, coordinates of two Z3s
                )
                for (e in refused) assertContains(e.message.orEmpty(), "different Z3s")
                assertFailsWith<IllegalArgumentException> { emptyModel()[foreign] }
                assertFailsWith<IllegalArgumentException> { foreign.read(emptyModel()) }
            }
        } finally { other.close() }
    }
}
