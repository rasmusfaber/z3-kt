package xyz.faber.z3.consumer

import xyz.faber.z3.*
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds

// Helpers that a user of 0.1.0 wrote, because that version had no reader of a real term as a whole number and no
// list form of solveUnique and solutions. The library has all three now, under the same names, and a project that
// moves up keeps calling its own: this package sees the library as a consumer does, through a star import.

private val called = mutableListOf<String>()

fun Z3Model.int(r: RealTerm): Int = double(r).roundToInt()

fun Z3Solver.solveUnique(terms: List<Term<*>>): UniqueOutcome {
    called += "solveUnique"
    return solveUnique(terms.first(), *terms.drop(1).toTypedArray())
}

fun Z3Solver.solutions(terms: List<Term<*>>, limit: Int): List<Z3Model> {
    called += "solutions"
    return solutions(terms.first(), *terms.drop(1).toTypedArray(), limit = limit)
}

class OwnHelpersTest {
    @Test fun `a reader of one's own for a real term is the one called`() {
        z3 {
            val s = solver(); val r by real
            s.add(r * 2 eq 3)
            val m = s.solve().modelOrThrow()
            assertEquals(2, m.int(r))                                           // 3/2, rounded: the library's reader throws for a fraction
            assertFailsWith<ArithmeticException> { m.long(r) }                  // no long of one's own, so this is the library's
            assertFailsWith<ArithmeticException> { m.ints(listOf(r)) }
        }
    }

    @Test fun `list forms of one's own for solveUnique and solutions are the ones called`() {
        z3 {
            val s = solver(); val xs = int.list("x", 2)
            s.add(xs[0] eq 1, xs[1] inRange 2..3)
            called.clear()
            assertIs<Ambiguous>(s.solveUnique(xs)); assertEquals(2, s.solutions(xs, limit = 5).size)
            assertEquals(listOf("solveUnique", "solutions"), called)
            // Where one's own do not fit, the library's forms are in reach.
            assertIs<Ambiguous>(s.solveUnique(xs, xs)); assertIs<Ambiguous>(s.solveUnique(xs, timeout = 5.seconds))
            assertEquals(2, s.solutions(xs, xs, limit = 5).size); assertEquals(2, s.solutions(xs, limit = 5, timeout = 5.seconds).size)
            assertEquals(2, called.size)
        }
    }
}
