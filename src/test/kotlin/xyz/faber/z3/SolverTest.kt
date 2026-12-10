package xyz.faber.z3

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class SolverTest {
    @Test fun `unsat names the labelled constraints and says when the core is partial`() {
        z3 {
            val s = solver(); val x by int
            s.add("x is small", x lt 2); s.add("x is large", x gt 3)
            assertEquals(true, s.scoped { s.add(x gt 100); assertIs<Unsat>(s.solve()).coreIsPartial })
            val out = assertIs<Unsat>(s.solve())                                // the unlabelled constraint went with its scope
            assertEquals(setOf("x is small", "x is large"), out.core.toSet()); assertEquals(false, out.coreIsPartial)
            val assumed = solver(); assumed.add("x is not negative", x ge 0)
            assertEquals(Unsat(listOf("x is not negative"), true), assumed.solve(x lt 0))   // the assumption is no label
        }
    }

    @Test fun `a per-call timeout holds for its call only`() {
        z3 {
            val s = solver()
            s.scoped {
                s.add(hardUnsat(10))                                            // refuted in seconds
                val cutOff = assertIs<Unknown>(s.solve(timeout = 20.milliseconds))   // not 1 ms: now and then Z3 misses a timer that short
                assertFailsWith<NoModelException> { cutOff.modelOrNull() }      // null is for a proven Unsat only
            }
            s.add(hardUnsat(9))                                                 // refuted in about half a second
            assertIs<Unsat>(s.solve())                                          // not cut off after 20 ms: "no timeout" is back
        }
    }

    @Test fun `after a per-call timeout the configured timeout is back`() {
        z3 {
            for (configured in listOf<Any>(50.milliseconds, 50)) {              // a Duration, and an Int of milliseconds
                val s = solver()
                s.add(hardUnsat(11))                                            // refuted in a few seconds
                s.configure("timeout" to configured)
                assertIs<Unknown>(s.solve(timeout = 20.milliseconds))
                assertIs<Unknown>(s.solve())                                    // with no timeout in force this check ends in Unsat
            }
        }
    }

    @Test fun `a model does not read a term of another Z3`() {
        Z3().use { other ->
            z3 {
                assertFailsWith<IllegalArgumentException> { emptyModel().double(other.real("r")) }   // unchecked, raw Z3 reads 0.0
            }
        }
    }

    @Test fun `a boolean that Z3 leaves unevaluated throws instead of reading as false`() {
        z3 {
            val s = solver(); val y by int
            s.add(y eq 3)
            val open = exists(int) { x -> x gt y }                              // true in every model; Z3 does not evaluate it
            assertFailsWith<ArithmeticException> { s.solve().modelOrThrow()[open] }
        }
    }

    @Test fun `a small irrational value keeps its significant digits`() {
        z3 {
            val nl = Z3Solver(this, ctx.mkTactic("qfnra-nlsat").solver); val r by real
            nl.add(r * r eq BigDecimal("2E-40"), r gt 0)
            val m = nl.solve(timeout = 20.seconds).modelOrThrow()
            assertEquals(1.4142135623730951e-20, m.double(r), 1e-34)            // with 17 decimal places this read as 0.0
        }
    }
}
