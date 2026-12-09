package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TheoriesTest {
    object A { enum class Kind { X, Y } }
    object B { enum class Kind { X, Z } }

    @Test fun `arrays`() {
        z3 {
            val s = solver(); val mem by array(int, int); val i by int
            assertEquals(42, emptyModel().int(mem.store(int.of(3), int.of(42))[int.of(3)]))
            s.add(mem[i] eq 7, i gt 100)
            val m = s.solve().modelOrThrow()
            assertEquals(7, m.int(mem[i])); assertTrue(m.int(i) > 100)
        }
    }

    @Test fun `functions and quantifiers`() {
        z3 {
            val f by function(int, int); val g by function(int, bool, int); val a by int
            val s = solver()
            s.add(f(int.of(3)) eq 10, g(int.of(1), bool.of(true)) eq 5)
            val m = s.solve().modelOrThrow()
            assertEquals(10, m.int(f(int.of(3)))); assertEquals(5, m.int(g(int.of(1), bool.of(true))))

            val proof = solver()
            proof.add(forAll(int) { x -> f(x) gt x })
            proof.add(!(f(f(a)) gt a))                                          // the negation of the claim
            assertIs<Unsat>(proof.solve())

            val witness = solver()
            witness.add(exists(int) { x -> allOf(x * x eq 49, x gt 0) }, forAll(int, int) { x, y -> anyOf(x le y, y le x) })
            assertIs<Sat>(witness.solve())
            assertFailsWith<IllegalArgumentException> { function(int, int)("f") }   // function names share the registry
        }
    }

    @Test fun `a quantifier takes sort objects of its own Z3`() {
        val other = Z3()
        try {
            z3 {
                val p by bool
                // The body does not mention the bound variable, so it is a term of this Z3 and nothing else would object:
                // raw Z3 checks the context of a quantifier's body, not of its bound constants.
                assertFailsWith<IllegalArgumentException> { forAll(other.int) { _ -> p } }
                assertFailsWith<IllegalArgumentException> { forAll(int, other.int) { _, _ -> p } }
                assertFailsWith<IllegalArgumentException> { exists(other.int) { _ -> p } }
                assertFailsWith<IllegalArgumentException> { exists(other.int, int) { _, _ -> p } }
            }
        } finally { other.close() }
    }

    @Test fun `the slots of arrays and functions check sort, width and signedness`() {
        z3 {
            val s8 = sbits(8); val k by s8
            val byIndex by array(s8, int); val byElement by array(int, s8)
            val f by function(s8, int); val g by function(s8, s8, int)
            // Every sbits/ubits term is a BvTerm<BigInteger>, so each of these compiles, and Z3 cannot see signedness:
            // the stored 200 would read back as -56.
            for (wrong in listOf(ubits(8).lit(200), sbits(12).lit(-56))) {   // the other signedness, the other width
                assertFailsWith<IllegalArgumentException> { byIndex[wrong] }
                assertFailsWith<IllegalArgumentException> { byIndex.store(wrong, int.of(1)) }
                assertFailsWith<IllegalArgumentException> { byElement.store(int.of(1), wrong) }
                assertFailsWith<IllegalArgumentException> { f(wrong) }
                assertFailsWith<IllegalArgumentException> { g(wrong, k) }
                assertFailsWith<IllegalArgumentException> { g(k, wrong) }
            }
            // A term of the slot's width and signedness is accepted, whichever sbits(8) object made it.
            assertEquals(-56, emptyModel().int(byElement.store(int.of(1), sbits(8).lit(-56))[int.of(1)]))
            val s = solver()
            s.add(k eq sbits(8).lit(-56), byIndex[k] eq 7, f(k) eq 1, g(k, sbits(8).lit(-1)) eq 2)
            val m = s.solve().modelOrThrow()
            assertEquals(-56, m.int(k)); assertEquals(7, m.int(byIndex[k]))
            assertEquals(1, m.int(f(k))); assertEquals(2, m.int(g(k, sbits(8).lit(-1))))
        }
    }

    @Test fun `enums read back as the Kotlin enum`() {
        z3 {
            val s = solver(); val c by enumOf<Colour>(); val d by enumOf<Colour>(); val e by enumOf<Colour>()
            s.add(c neq Colour.RED, c neq Colour.BLUE, distinct(c, d, e), d eq Colour.BLUE)
            val m = s.solve().modelOrThrow()
            assertEquals(Colour.GREEN, m[c]); assertEquals(Colour.BLUE, m[d]); assertEquals(Colour.RED, m[e])
            assertEquals(Colour.GREEN, emptyModel()[ite(bool.of(true), enumOf<Colour>().of(Colour.GREEN), Colour.RED)])
            assertEquals(Colour.RED, emptyModel()[ite(bool.of(true), Colour.RED, enumOf<Colour>().of(Colour.GREEN))])
            assertFailsWith<IllegalArgumentException> { enumOf<Colour>().wrap(ctx.mkInt(1)) }
        }
    }

    @Test fun `equalities of the other theories, two bound variables, same-named enums`() {
        z3 {
            val mem by array(int, int); val strings = sortOf(ctx.stringSort); val a by strings
            val c by enumOf<A.Kind>(); val d by enumOf<A.Kind>(); val e by enumOf<B.Kind>()   // two enum classes with one simple name
            val m0 = emptyModel()
            assertEquals(true, m0[mem.store(int.of(1), int.of(2)) eq mem.store(int.of(1), int.of(2))])
            assertEquals(false, m0[mem.store(int.of(1), int.of(2)) neq mem.store(int.of(1), int.of(2))])
            val s = solver()
            s.add(a eq strings.wrap(ctx.mkString("abc")), c eq d, d eq A.Kind.Y, e eq B.Kind.Z)
            s.add(exists(int, int) { x, y -> allOf(x gt y, y gt 5) })
            val m = s.solve().modelOrThrow()
            assertEquals("abc", m[a].string); assertEquals(A.Kind.Y, m[c]); assertEquals(B.Kind.Z, m[e])
        }
    }

    @Test fun `sorts without a class go through AnyTerm`() {
        z3 {
            val strings = sortOf(ctx.stringSort)
            val a by strings; val b by strings; val c by bool
            val s = solver()
            s.addRaw(ctx.mkEq(ctx.mkLength(a.raw), ctx.mkInt(3)))
            s.add(equal(b, ite(c, a, a)), a neq strings.wrap(ctx.mkString("abc")))
            val m = s.solve().modelOrThrow()
            assertEquals(3, m.int(int.wrap(ctx.mkLength(a.raw)))); assertEquals(m[a].string, m[b].string)
            assertFailsWith<IllegalArgumentException> { strings.wrap(ctx.mkInt(1)) }
        }
    }

    @Test fun `a term class the library does not know works with the generic helpers`() {
        z3 {
            val string = StringVars(this); val c by bool              // StringTerm and StringVars are the user-defined classes in ApiSurface.kt
            val first by string; val second by string
            val s = solver()
            s.add(equal(first, string.wrap(ctx.mkString("abc"))), distinct(first, second), c)
            val picked: StringTerm = ite(c, first, second)
            val m = s.solve().modelOrThrow()
            assertEquals("abc", m[picked]); assertNotEquals("abc", m[second])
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
            val xs = int.list("b", 3)                                           // the README declares these first, in the same z3 { }
            val a = real.vec("a", 2); val d = real.vec("d", 2)
            val mid by named { real.vec(it, 2) }
            s.add(a eq real.vecOf(1, 2), d - a eq real.vecOf(4, 1))
            s.add(mid * 2 eq a + d)
            val m = s.solve().modelOrThrow()
            val middle: List<Rational> = m[mid]
            val corner: List<Int> = m.ints(d.terms)
            assertEquals("[3, 5/2]", middle.toString()); assertEquals(listOf(5, 3), corner)
            assertEquals(listOf("a_0", "a_1", "d_0", "d_1", "mid_0", "mid_1"), (a.terms + d.terms + mid.terms).map { it.toString() })
            assertEquals(5, m.int(d[0])); assertEquals("b_0", xs[0].toString())
        }
    }

    @Test fun `a vector for each pass of a loop has the pass in its name or is made of fresh terms`() {
        z3 {
            val s = solver()
            val steps = List(3) { i -> real.vec("step$i", 2) } + List(3) { TermVec(List(2) { real.fresh("step") }) }
            assertEquals("[step1_0, step1_1]", steps[1].toString())
            assertEquals(12, steps.flatMap { it.terms }.toSet().size)           // twelve variables, none declared twice
            for ((i, step) in steps.withIndex()) s.add(step eq real.vecOf(i, i + 1))
            assertEquals(listOf(Rational(5), Rational(6)), s.solve().modelOrThrow()[steps[5]])
        }
    }

    @Test fun `variables whose names come from data are kept in a map`() {
        val midpoints = listOf(Triple("M", "A", "B"), Triple("N", "A", "M"))   // M is the midpoint of A and B, N of A and M
        z3 {
            val s = solver()
            val points = mutableMapOf<String, RealVec>()
            fun point(name: String) = points.getOrPut(name) { real.vec(name, 2) }
            for ((mid, a, b) in midpoints) s.add(point(mid) * 2 eq point(a) + point(b))
            s.add(point("A") eq real.vecOf(0, 0), point("B") eq real.vecOf(4, 2))
            assertEquals(listOf(Rational(1), Rational(1, 2)), s.solveUnique(point("N")).modelOrThrow()[point("N")])
            assertEquals(setOf("M", "A", "B", "N"), points.keys)
            val all = s.solveUnique(points.values.flatMap { it.terms }).modelOrThrow()   // every point of the map
            assertEquals(listOf(Rational(2), Rational(1)), all[point("M")])
        }
        z3 {
            val points = listOf("A", "B").associateWith { real.vec(it, 2) }    // the names are known beforehand
            fun point(name: String) = points.getValue(name)
            assertEquals("[A_0, A_1]", point("A").toString())
            assertFailsWith<NoSuchElementException> { point("C") }
        }
    }

    @Test fun `two bound variables are both bound, by the quantifier asked for`() {
        z3 {
            // Each claim is false only if both variables are bound by the quantifier written: with one of them left free,
            // or with forAll and exists exchanged, it becomes satisfiable.
            val claims = listOf(
                forAll(int, int) { x, y -> x + y eq x }, forAll(int, int) { x, y -> x + y eq y },
                !exists(int, int) { x, y -> x + y neq x }, !exists(int, int) { x, y -> x + y neq y },
            )
            for (claim in claims) {
                val s = solver(); s.add(claim)
                assertIs<Unsat>(s.solve(), "$claim")
            }
        }
    }

    @Test fun `array and AnyTerm equalities compare their two operands`() {
        z3 {
            val mem by array(int, int); val strings = sortOf(ctx.stringSort)
            val m = emptyModel()
            val two = mem.store(int.of(1), int.of(2)); val three = mem.store(int.of(1), int.of(3))
            assertEquals(false, m[two eq three]); assertEquals(true, m[two neq three])
            val abc = strings.wrap(ctx.mkString("abc")); val abd = strings.wrap(ctx.mkString("abd"))
            assertEquals(false, m[abc eq abd]); assertEquals(true, m[abc neq abd]); assertEquals(false, m[abc neq abc])
        }
    }

    @Test fun `the sort object of an array checks what it wraps`() {
        z3 {
            assertFailsWith<IllegalArgumentException> { array(int, int).wrap(ctx.mkInt(1)) }
            assertFailsWith<IllegalArgumentException> { array(int, int).wrap(ctx.mkConst("other", ctx.mkArraySort(ctx.intSort, ctx.boolSort))) }
        }
    }

    @Test fun `arrays read whole and pass through ite`() {
        z3 {
            val a by array(int, int); val b by array(int, int); val c by bool; val s = solver()
            s.add(c, a[int.of(1)] eq 5, b eq a.store(int.of(2), int.of(9)))
            val m = s.solve().modelOrThrow()
            assertEquals(5, m.int(ite(c, a, b)[int.of(1)])); assertEquals(9, m.int(b[int.of(2)]))
            assertEquals(ctx.mkArraySort(ctx.intSort, ctx.intSort), m[a].sort)   // the whole array is the raw model value
        }
    }
}
