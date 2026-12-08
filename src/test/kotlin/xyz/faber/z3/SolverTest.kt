package xyz.faber.z3

import com.microsoft.z3.Expr
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class SolverTest {
    @Test fun `sat gives a typed, completed model`() {
        z3 {
            val s = solver(); val x by int; val y by int; val unused by int
            s.add(x + y eq 10, x - y eq 2)
            val m = s.solve().modelOrThrow()
            assertEquals(6, m.int(x)); assertEquals(4, m.int(y)); assertEquals(0, m.int(unused))
        }
    }

    @Test fun `unsat names the labelled constraints and says when the core is partial`() {
        z3 {
            val s = solver(); val x by int
            s.add("x is small", x lt 2); s.add("x is large", x gt 3)
            val out = assertIs<Unsat>(s.solve())
            assertEquals(setOf("x is small", "x is large"), out.core.toSet()); assertEquals(false, out.coreIsPartial)
            assertEquals(null, out.modelOrNull())
            val e = assertFailsWith<NoModelException> { out.modelOrThrow() }
            assertEquals(out, e.outcome); assertContains(e.message.orEmpty(), "Unsat")
            s.add(x gt 100)
            assertEquals(true, assertIs<Unsat>(s.solve()).coreIsPartial)
        }
    }

    @Test fun `unknown is its own outcome and a per-call timeout does not stick`() {
        z3 {
            val s = solver()
            s.add(hardUnsat())
            s.configure("timeout" to 1500.milliseconds)
            val out = assertIs<Unknown>(s.solve(timeout = 100.milliseconds))
            assertTrue(out.reason.isNotEmpty())
            assertFailsWith<NoModelException> { out.modelOrNull() }
            val elapsed = measureTime { assertIs<Unknown>(s.solve()) }
            assertTrue(elapsed > 1.seconds, "the configured timeout must be back in force, but the call took $elapsed")
            s.configure("timeout" to 700)                                       // the same, configured as an Int of milliseconds
            assertIs<Unknown>(s.solve(timeout = 50.milliseconds))
            val again = measureTime { assertIs<Unknown>(s.solve()) }
            assertTrue(again > 500.milliseconds, "the configured timeout must be back in force, but the call took $again")
        }
    }

    @Test fun `an assumption holds for one call only, and division by zero is unconstrained`() {
        z3 {
            val s = solver(); val x by int; val r by real
            s.add(x ge 0)
            assertIs<Unsat>(s.solve(x lt 0)); assertEquals(5, s.solve(x eq 5).modelOrThrow().int(x)); assertIs<Sat>(s.solve())
            s.add(x.ediv(0) eq 5, x.emod(0) eq 6, r / 0 eq 7)                   // Z3 gives division by zero no fixed value
            assertIs<Sat>(s.solve())
        }
    }

    @Test fun `scoped constraints are dropped, labels may repeat, and old models stay readable`() {
        z3 {
            val s = solver(); val x by int
            s.add(x ge 0, x le 10)
            val first = s.solve().modelOrThrow()
            val firstX = first.int(x)
            for (bound in listOf(3, 7)) {
                val inner = s.scoped { s.add("bound", x gt bound); s.solve().modelOrThrow().int(x) }
                assertTrue(inner > bound)
            }
            assertIs<Unsat>(s.scoped { s.add(x gt 10); s.solve() })
            s.add(x neq firstX)
            assertNotEquals(firstX, s.solve().modelOrThrow().int(x))
            assertEquals(firstX, first.int(x))                                  // a model is a snapshot
        }
    }

    @Test fun `parameters are validated at once`() {
        z3 {
            val s = solver()
            s.configure("random_seed" to 3)
            val e = assertFailsWith<IllegalArgumentException> { s.configure("no_such_parameter" to 1) }
            assertEquals("unknown parameter 'no_such_parameter'", e.message)    // not Z3's list of every legal parameter
            assertFailsWith<IllegalArgumentException> { s.configure("timeout" to "soon") }
        }
    }

    @Test fun `terms of another Z3 are rejected at every entry point`() {
        val other = Z3()
        try {
            z3 {
                val s = solver(); val foreign = other.int("f"); val x by int
                s.add(x eq 1)
                assertFailsWith<IllegalArgumentException> { s.add(foreign gt 0) }
                assertFailsWith<IllegalArgumentException> { s.add(listOf(foreign gt 0)) }
                assertFailsWith<IllegalArgumentException> { s.add("label", foreign gt 0) }
                assertFailsWith<IllegalArgumentException> { s.solve(foreign gt 0) }
                val m = s.solve().modelOrThrow()
                assertFailsWith<IllegalArgumentException> { m[foreign] }
                assertFailsWith<IllegalArgumentException> { m[listOf(foreign)] }
                assertFailsWith<IllegalArgumentException> { m.int(foreign) }
                assertFailsWith<IllegalArgumentException> { m.long(foreign) }
                assertFailsWith<IllegalArgumentException> { m.ints(listOf(foreign)) }
                assertFailsWith<IllegalArgumentException> { m.double(other.real("fr")) }
            }
        } finally { other.close() }
    }

    @Test fun `a term that escaped a closed Z3 is rejected like any other foreign term`() {
        val escaped = z3 { bool("e") }
        z3 {
            val s = solver()
            assertFailsWith<IllegalArgumentException> { s.add(escaped) }
            val m = s.solve().modelOrThrow()
            assertFailsWith<IllegalArgumentException> { m[escaped] }
        }
    }

    @Test fun `a solver that produces no core says the core is partial`() {
        z3 {
            val s = Z3Solver(this, ctx.mkTactic("smt").solver); val x by int   // a tactic solver has unsat_core off
            s.add("x is small", x lt 2); s.add("x is large", x gt 3)
            assertEquals(Unsat(emptyList(), true), s.solve())
        }
    }

    @Test fun `raw constraints, an adopted raw solver and an irrational value`() {
        z3 {
            val s = solver(); val x by int
            s.addRaw(ctx.mkGt(x.raw, ctx.mkInt(3)))
            assertTrue(s.solve().modelOrThrow().int(x) > 3)
            val nl = Z3Solver(this, ctx.mkTactic("qfnra-nlsat").solver); val r by real
            nl.add(r * r eq 2, r gt 0)
            val m = nl.solve().modelOrThrow()
            assertEquals(1.4142135623730951, m.double(r), 1e-12)
            val e = assertFailsWith<ArithmeticException> { m[r] }
            assertContains(e.message.orEmpty(), "model.double")
            assertFailsWith<ArithmeticException> { m.int(r.floor()) }
            val unevaluated = assertFailsWith<ArithmeticException> { m.double(r.floor().toReal()) }
            assertFalse("model.double" in unevaluated.message.orEmpty(), "advises the function that just threw: ${unevaluated.message}")
        }
    }

    @Test fun `a class of terms reads back as its own shape`() {
        data class Point(val x: Int, val y: Int)
        data class SymPoint(val x: IntTerm, val y: IntTerm) : Symbolic<Point> {
            override fun read(model: Z3Model) = Point(model.int(x), model.int(y))
        }
        z3 {
            val s = solver(); val p = SymPoint(int("px"), int("py"))
            s.add(p.x eq 3, p.y eq p.x + 1)
            assertEquals(Point(3, 4), s.solve().modelOrThrow()[p])
        }
    }

    @Test fun `a direct read is checked like every other model entry point`() {
        val escaped = z3 { int("e") + 1 }
        val other = Z3()
        try {
            z3 {
                val m = emptyModel()
                // Terms of an open Z3 first: unchecked, raw Z3 answers them with garbage (a foreign boolean reads as false).
                assertFailsWith<IllegalArgumentException> { other.int("fi").read(m) }
                assertFailsWith<IllegalArgumentException> { other.bool("fb").read(m) }
                assertFailsWith<IllegalArgumentException> { other.real("fr").read(m) }
                assertFailsWith<IllegalArgumentException> { other.int8("fv").read(m) }
                assertFailsWith<IllegalArgumentException> { other.enumOf<Colour>()("fc").read(m) }
                assertFailsWith<IllegalArgumentException> { other.array(other.int, other.int)("fa").read(m) }
                assertFailsWith<IllegalArgumentException> { other.sortOf(other.ctx.stringSort)("fs").read(m) }
                assertFailsWith<IllegalArgumentException> { m[Symbolic { model -> other.int("fj").read(model) }] }
                // Last, so that a missing check fails above with a message: unchecked, a term of a closed Z3 ends the JVM (SIGSEGV).
                assertFailsWith<IllegalArgumentException> { escaped.read(m) }
            }
        } finally { other.close() }
    }

    @Test fun `a boolean that Z3 leaves unevaluated throws instead of reading as false`() {
        z3 {
            val s = solver(); val y by int
            s.add(y eq 3)
            val m = s.solve().modelOrThrow()
            val open = exists(int) { x -> x gt y }                              // true in every model; Z3 does not evaluate it
            assertFailsWith<ArithmeticException> { m[open] }
            assertFailsWith<ArithmeticException> { m[!open] }                   // unchecked, a formula and its negation both read false
            assertEquals(true, m[y eq 3]); assertEquals(false, m[y eq 4])
            assertEquals(true, m[exists(int) { x -> anyOf(x le 0, x gt 0) }])   // a quantifier that Z3 does simplify still reads
        }
    }

    @Test fun `every read of an unevaluated term throws the same exception`() {
        z3 {
            val m = emptyModel()
            val undecided = exists(int) { x -> x * x eq 49 }
            assertFailsWith<ArithmeticException> { m[ite(undecided, int8.of(1), int8.of(2))] }
            assertFailsWith<ArithmeticException> { m[ite(undecided, enumOf<Colour>().of(Colour.RED), Colour.BLUE)] }
            assertFailsWith<ArithmeticException> { m[ite(undecided, int.of(1), 2)] }
            assertFailsWith<ArithmeticException> { m.double(ite(undecided, real.of(1), 2)) }
        }
    }

    @Test fun `an irrational value keeps its significant digits at any magnitude`() {
        z3 {
            val nl = Z3Solver(this, ctx.mkTactic("qfnra-nlsat").solver); val r by real; val big by real
            nl.add(r * r eq BigDecimal("2E-40"), r gt 0, big * big eq BigDecimal("2E+40"), big gt 0)
            val m = nl.solve(timeout = 20.seconds).modelOrThrow()
            assertEquals(1.4142135623730951e-20, m.double(r), 1e-34)            // with 17 decimal places this read as 0.0
            assertEquals(1.4142135623730951e20, m.double(big), 1e6)
        }
    }

    @Test fun `a term of every class reads with completion`() {
        z3 {
            val mem by array(int, int)
            val m = solver().solve().modelOrThrow()                             // an empty model: no constraint mentions a variable below
            assertEquals(Rational(0), m[real("r")]); assertEquals(0.0, m.double(real("d"))); assertEquals(0.toByte(), m[int8("b")])
            assertEquals(true, m[!bool("p")])                                   // left unevaluated, this read would throw
            assertTrue(m[enumOf<Colour>()("c")] in Colour.entries)
            assertNotEquals(mem.raw, m[mem]); assertEquals("", m[sortOf(ctx.stringSort)("s")].string)
        }
    }

    @Test fun `the core is partial with an assumption, a raw constraint or what an adopted solver came with`() {
        z3 {
            val x by int
            val assumed = solver(); assumed.add("x is not negative", x ge 0)
            assertEquals(Unsat(listOf("x is not negative"), true), assumed.solve(x lt 0))   // the assumption is no label
            val withRaw = solver(); withRaw.add("x is small", x lt 2); withRaw.addRaw(ctx.mkGt(x.raw, ctx.mkInt(100)))
            assertEquals(Unsat(listOf("x is small"), true), withRaw.solve())
            val raw = ctx.mkSolver(); raw.add(ctx.mkGt(x.raw, ctx.mkInt(100)))
            val adopted = Z3Solver(this, raw); adopted.add("x is small", x lt 2)
            assertEquals(Unsat(listOf("x is small"), true), adopted.solve())
        }
    }

    @Test fun `coreIsPartial forgets the unlabelled constraints of a dropped scope and keeps the outer ones`() {
        z3 {
            val s = solver(); val x by int
            s.add("x is small", x lt 2); s.add("x is large", x gt 3)
            assertEquals(true, s.scoped { s.add(x gt 100); assertIs<Unsat>(s.solve()).coreIsPartial })
            assertEquals(false, assertIs<Unsat>(s.solve()).coreIsPartial)       // the unlabelled constraint went with its scope
            s.add(x gt 100)
            assertEquals(true, s.scoped { assertIs<Unsat>(s.solve()).coreIsPartial })
            assertEquals(true, assertIs<Unsat>(s.solve()).coreIsPartial)        // one from outside the scope is still counted after it
        }
    }

    @Test fun `configure sends a Duration as milliseconds`() {
        z3 {
            val s = solver()
            s.add(hardUnsat())
            s.configure("timeout" to 1200.milliseconds)
            val elapsed = measureTime { assertIs<Unknown>(s.solve()) }          // no per-call timeout came before: this is what configure sent
            assertTrue(elapsed > 1.seconds, "the configured timeout is 1.2 s, but the call took $elapsed")
        }
    }

    @Test fun `a timeout configured as an Int is put back after a per-call timeout`() {
        z3 {
            val s = solver()
            s.add(hardUnsat())
            s.configure("timeout" to 600)                                       // on a fresh solver: no earlier Duration to fall back on
            assertIs<Unknown>(s.solve(timeout = 50.milliseconds))
            assertIs<Unknown>(s.solve())                                        // with no timeout in force this check ends in Unsat, much later
        }
    }

    @Test fun `of two timeouts in one configure call the last is the one put back`() {
        z3 {
            val s = solver()
            s.add(hardUnsat())
            s.configure("timeout" to 30_000, "timeout" to 300)                  // Z3 applies the last
            assertIs<Unknown>(s.solve(timeout = 50.milliseconds))
            val elapsed = measureTime { assertIs<Unknown>(s.solve()) }
            assertTrue(elapsed < 10.seconds, "300 ms must be back in force, but the call took $elapsed")
        }
    }

    @Test fun `a timeout below a millisecond is still a timeout`() {
        z3 {
            val s = solver()
            s.add(hardUnsat())
            assertIs<Unknown>(s.solve(timeout = 500.microseconds))              // sent as 1 ms: Z3 reads 0 as no timeout
        }
    }

    @Test fun `a parameter value of an unsupported type is rejected`() {
        z3 {
            val s = solver()
            assertFailsWith<IllegalArgumentException> { s.configure("timeout" to 5L) }   // a Long is sent as nothing at all
        }
    }

    @Test fun `a rejected add asserts nothing, and addRaw rejects an expression of another Z3`() {
        Z3().use { other ->
            z3 {
                val s = solver(); val x by int
                s.add(x eq 1)
                assertFailsWith<IllegalArgumentException> { s.add(x eq 2, other.int("f") gt 0) }   // x eq 2 must not get in ahead of the check
                assertEquals(1, s.solve().modelOrThrow().int(x))
                assertFailsWith<IllegalArgumentException> { s.addRaw(other.ctx.mkBoolConst("g")) }
            }
        }
    }

    @Test fun `a per-call timeout leaves a solver that was never configured without one`() {
        z3 {
            val s = solver()
            s.add(hardUnsat(10))                                                // refuted in about a second
            assertIs<Unknown>(s.solve(timeout = 20.milliseconds))
            assertIs<Unsat>(s.solve())                                          // not cut off: "no timeout" is back
        }
    }

    @Test fun `model reads check a term class the library did not write`() {
        class Own(z3: Z3, override val raw: Expr<*>) : Term<String>(z3) {
            override fun wrap(raw: Expr<*>): Own = Own(z3, raw)
            override fun read(model: Z3Model): String = "read"                  // makes no check of its own, and no library read is behind it
        }
        Z3().use { other ->
            z3 {
                val m = emptyModel()
                assertEquals("read", m[Own(this, ctx.mkInt(1))])
                assertFailsWith<IllegalArgumentException> { m[Own(other, other.ctx.mkInt(1))] }
            }
        }
    }

    @Test fun `an irrational value keeps its significant digits down to the smallest doubles`() {
        z3 {
            val nl = Z3Solver(this, ctx.mkTactic("qfnra-nlsat").solver); val r by real; val tiny by real
            nl.add(r * r eq BigDecimal("2E-600"), r gt 0, tiny * tiny eq BigDecimal("2E-646"), tiny gt 0)
            val m = nl.solve(timeout = 20.seconds).modelOrThrow()
            assertEquals(1.4142135623730951e-300, m.double(r))                  // its 17 digits start at the 300th decimal place
            assertEquals(1.5e-323, m.double(tiny))                              // 1.414e-323 is nearest to the subnormal 3 * 2^-1074
        }
    }
}
