package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class TheoriesTest {
    @Test fun `the slots of arrays and functions check signedness`() {
        z3 {
            val s8 = sbits(8); val k by s8
            val byIndex by array(s8, int); val byElement by array(int, s8)
            val f by function(s8, int); val g by function(s8, s8, int)
            // Every sbits/ubits term is a BvTerm<BigInteger>, so each of these compiles, and Z3 cannot see signedness:
            // the stored 200 would read back as -56.
            val unsigned = ubits(8).lit(200)
            assertFailsWith<IllegalArgumentException> { byIndex[unsigned] }
            assertFailsWith<IllegalArgumentException> { byIndex.store(unsigned, int.of(1)) }
            assertFailsWith<IllegalArgumentException> { byElement.store(int.of(1), unsigned) }
            assertFailsWith<IllegalArgumentException> { f(unsigned) }
            assertFailsWith<IllegalArgumentException> { g(unsigned, k) }
            assertFailsWith<IllegalArgumentException> { g(k, unsigned) }
            // A term of the slot's width and signedness is accepted, whichever sbits(8) object made it.
            assertEquals(-56, emptyModel().int(byElement.store(int.of(1), sbits(8).lit(-56))[int.of(1)]))
        }
    }

    @Test fun `every bound variable is bound, by the quantifier asked for`() {
        z3 {
            // Each claim is false only if every variable is bound by the quantifier written. With a variable left free
            // the solver picks 0 for it, and with forAll and exists exchanged the claim is true: satisfiable either way.
            val claims = listOf(
                forAll(int) { x -> x neq 0 }, !exists(int) { x -> x eq 0 },
                forAll(int, int) { x, y -> anyOf(x eq 0, y eq 0) }, !exists(int, int) { x, y -> allOf(x neq 0, y neq 0) },
            )
            for (claim in claims) {
                val s = solver(); s.add(claim)
                assertIs<Unsat>(s.solve(), "$claim")
            }
        }
    }

    @Test fun `enums read back as the Kotlin enum`() {
        z3 {
            val s = solver(); val c by enumOf<Colour>(); val d by enumOf<Colour>(); val e by enumOf<Colour>()
            s.add(c neq Colour.RED, c neq Colour.BLUE, distinct(c, d, e), d eq Colour.BLUE)
            val m = s.solve().modelOrThrow()
            assertEquals(Colour.GREEN, m[c]); assertEquals(Colour.BLUE, m[d]); assertEquals(Colour.RED, m[e])
        }
    }

    // Snippets of the README, with the values that its comments state.

    @Test fun `named gives a class of terms a by-delegate`() {
        z3 {
            val s = solver()                                                    // SymVisit is the class of terms in ApiSurface.kt
            val stay by named { name -> SymVisit(int("${name}_day"), bool("${name}_overnight")) }
            assertEquals("stay_day", stay.day.toString()); assertEquals("stay_overnight", stay.overnight.toString())
            s.add(stay.day ge 1, stay.overnight, stay endsBefore SymVisit(int.of(3), bool.of(false)))
            val visit = s.solveUnique(stay.day, stay.overnight).modelOrThrow()[stay]
            assertEquals(Visit(day = 1, overnight = true), visit)
        }
    }

    @Test fun `a relation between points is written once with vectors`() {
        z3 {
            val s = solver()
            val a = real.vec("a", 2); val d = real.vec("d", 2)
            val mid by named { real.vec(it, 2) }
            s.add(a eq real.vecOf(1, 2), d - a eq real.vecOf(4, 1))
            s.add(mid * 2 eq a + d)
            val m = s.solve().modelOrThrow()
            val middle: List<Rational> = m[mid]
            val corner: List<Int> = m.ints(d.terms)
            assertEquals("[3, 5/2]", middle.toString()); assertEquals(listOf(5, 3), corner)
        }
    }
}
