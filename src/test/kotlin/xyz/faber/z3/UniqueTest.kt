package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class UniqueTest {
    /** x + 2y = 7 and, when [both], 3x - y = 0 as well, which leaves x = 1 and y = 3 only. */
    private fun Z3.equations(s: Z3Solver, both: Boolean): Pair<RealTerm, RealTerm> {
        val x by real; val y by real
        s.add(x + y * 2 eq 7)
        if (both) s.add(x * 3 - y eq 0)
        return x to y
    }

    @Test fun `unique, ambiguous and unsat`() {
        z3 {
            val s = solver(); val (x, y) = equations(s, both = true)
            val before = s.raw.assertions.size
            val unique = assertIs<Unique>(s.solveUnique(x, y))
            assertEquals(Rational(1), unique.model[x]); assertEquals(Rational(3), unique.model[y])
            assertEquals(before, s.raw.assertions.size); assertEquals(0, s.raw.numScopes)   // the solver is left as it was
        }
        z3 {
            val s = solver(); val (x, y) = equations(s, both = false)
            val ambiguous = assertIs<Ambiguous>(s.solveUnique(x, y))
            assertNotEquals(ambiguous.first[x] to ambiguous.first[y], ambiguous.second[x] to ambiguous.second[y])
        }
        z3 {
            val s = solver(); val x by int
            s.add(x gt 3, x lt 2)
            assertIs<Unsat>(s.solveUnique(x))
        }
    }

    @Test fun `uniqueness is relative to the listed terms and works for irrational values`() {
        z3 {
            val s = solver(); val x by int; val y by int
            s.add(x + y eq 10, x ge 0, y ge 0)
            assertIs<Unique>(s.solveUnique(x + y)); assertIs<Ambiguous>(s.solveUnique(x))
            val nl = solver(); val r by real
            nl.add(r * r eq 2)
            assertIs<Ambiguous>(nl.solveUnique(r))
            nl.add(r gt 0)
            assertEquals(1.4142135623730951, assertIs<Unique>(nl.solveUnique(r)).model.double(r), 1e-9)
        }
    }

    @Test fun `three moving points are met by one moving point only`() {
        // Built backwards from the solution: a point that starts at `start` and moves with `velocity` meets target i at
        // times[i], so a target with velocity w starts at start + times[i] * (velocity - w). UniqueSlowTest has the same
        // with large numbers.
        val start = listOf(5L, -2, 9); val velocity = listOf(2L, -5, 4)
        val times = listOf(2L, 4, 7)
        val targetVelocities = listOf(listOf(1L, -2, 0), listOf(-2L, 3, 1), listOf(4L, 0, -3))
        z3 {
            val s = solver(); val x by int; val y by int; val z by int; val vx by int; val vy by int; val vz by int
            for ((i, w) in targetVelocities.withIndex()) {
                val from = List(3) { start[it] + times[i] * (velocity[it] - w[it]) }   // where the target starts
                val t = int("t$i")
                s.add(t ge 0, x + t * vx eq from[0] + t * w[0], y + t * vy eq from[1] + t * w[1], z + t * vz eq from[2] + t * w[2])
            }
            assertEquals(start, assertIs<Unique>(s.solveUnique(x, y, z, timeout = 60.seconds)).model.longs(listOf(x, y, z)))
        }
    }

    @Test fun `an unknown second check is undecided, with the solution found`() {
        z3 {
            val s = solver(); val p by bool
            s.add(anyOf(p, hardUnsat()))                                       // p = true is found at once; refuting everything else is slow
            val undecided = assertIs<Undecided>(s.solveUnique(p, timeout = 200.milliseconds))
            assertEquals(true, undecided.model[p]); assertTrue(undecided.reason.isNotEmpty())
            assertEquals(0, s.raw.numScopes)
            assertFailsWith<NotUniqueException> { undecided.modelOrThrow() }   // it has a model, and modelOrThrow does not give it
        }
    }

    @Test fun `solutions enumerates eagerly up to a limit`() {
        z3 {
            val s = solver(); val x by int; val y by int
            s.add(x inRange 1..3, y inRange 0..1)
            assertEquals(listOf(1, 2, 3), s.solutions(x, limit = 10).map { it.int(x) }.sorted())   // three, not six: y is not listed
            assertEquals(6, s.solutions(x, y, limit = 10).size)
            assertEquals(2, s.solutions(x, limit = 2).size)
            assertEquals(listOf(1, 2, 3, 4), s.solutions(x + y, limit = 10).map { it.int(x + y) }.sorted())
            assertEquals(0, s.raw.numScopes); assertIs<Sat>(s.solve())
            s.add(x gt 5)
            assertEquals(emptyList(), s.solutions(x, limit = 10))
        }
    }

    @Test fun `an unknown check during enumeration throws with what was found`() {
        z3 {
            val s = solver(); val p by bool
            s.add(anyOf(p, hardUnsat()))
            val e = assertFailsWith<IncompleteEnumerationException> { s.solutions(p, limit = 5, timeout = 200.milliseconds) }
            assertEquals(1, e.found.size); assertEquals(true, e.found[0][p]); assertEquals(0, s.raw.numScopes)
        }
    }

    @Test fun `an optimum can be reached in more than one way`() {
        z3 {
            val all = staffings(rotaPatterns, rotaNeed); val fewest = all.minOf { it.sum() }
            val optimal = all.filter { it.sum() == fewest }
            assertEquals(2, optimal.size)                                       // the rota can be staffed with the fewest people in two ways
            val s = solver(); val hired = int.list("hired", rotaPatterns.size)
            s.add(hired.map { it ge 0 })
            for ((day, people) in rotaNeed.withIndex()) s.add(hired.filterIndexed { p, _ -> day in rotaPatterns[p] }.sum() eq people)
            s.add(hired.sum() eq fewest)                                        // the optimum, pinned on a plain solver
            val ambiguous = assertIs<Ambiguous>(s.solveUnique(hired[0], *hired.drop(1).toTypedArray()))
            assertEquals(optimal.toSet(), setOf(ambiguous.first.ints(hired), ambiguous.second.ints(hired)))
        }
    }

    @Test fun `terms of another Z3 are rejected`() {
        val other = Z3()
        try {
            z3 {
                val s = solver(); val x by int; val foreign = other.int("f")
                s.add(x eq 1)
                assertFailsWith<IllegalArgumentException> { s.solveUnique(foreign) }
                assertFailsWith<IllegalArgumentException> { s.solveUnique(x, foreign) }
                assertFailsWith<IllegalArgumentException> { s.solutions(foreign, limit = 1) }
            }
        } finally { other.close() }
    }

    @Test fun `a limit below one is rejected`() {
        z3 {
            val s = solver(); val x by int
            assertFailsWith<IllegalArgumentException> { s.solutions(x, limit = 0) }
            assertEquals(0, s.raw.numScopes)
        }
    }

    @Test fun `an unknown first check is unknown, not unsat`() {
        z3 {
            val s = solver(); val p by bool
            s.add(hardUnsat())                                                  // slow to refute, so the first check runs into the timeout
            assertIs<Unknown>(s.solveUnique(p, timeout = 200.milliseconds))
        }
    }

    @Test fun `a term the constraints do not mention is not unique`() {
        z3 {
            val s = solver(); val x by int; val free by int; val flag by bool
            s.add(x eq 1)                                                       // the model has no entry for free or flag
            assertIs<Ambiguous>(s.solveUnique(free)); assertEquals(2, s.solutions(flag, limit = 5).size)
        }
    }

    /** The lines of what modelOrThrow says about an answer that is not unique. */
    private fun notUnique(answer: UniqueOutcome): List<String> =
        assertFailsWith<NotUniqueException> { answer.modelOrThrow() }.message.orEmpty().lines()

    @Test fun `every listed vector and every listed list of terms is asked about`() {
        z3 {
            // Only the last coordinate of q is free: an answer that left out a vector, a list or a coordinate would be Unique.
            val s = solver(); val p = real.vec("p", 2); val q = real.vec("q", 2)
            s.add(p eq real.vecOf(1, 3), q[0] eq 1)
            for ((a, b) in listOf(p to q, q to p)) {
                assertIs<Ambiguous>(s.solveUnique(a, b)); assertIs<Ambiguous>(s.solveUnique(a.terms, b.terms))
            }
        }
    }

    @Test fun `no terms at all is refused`() {
        z3 {
            val s = solver()
            assertFailsWith<IllegalArgumentException> { s.solveUnique(emptyList<IntTerm>()) }
        }
    }

    @Test fun `solutions lists the models that differ in a vector's coordinates`() {
        z3 {
            val s = solver(); val v = int.vec("v", 2); val w = int.vec("w", 1)
            s.add(v[0] inRange 1..3, v[1] inRange 0..1, w[0] inRange 0..1)
            // Twelve: a form that left out a vector, a list or a coordinate would list fewer, and a list shorter than the limit counts as complete.
            assertEquals(12, s.solutions(v, w, limit = 20).size); assertEquals(12, s.solutions(v.terms, w.terms, limit = 20).size)
        }
    }

    @Test fun `an ambiguous answer names the terms that differ, with both values as the model reads them`() {
        z3 {
            val s = solver(); val p = real.vec("p", 2); val b by int8
            s.add(p[0] eq 1, anyOf(p[1] eq 1, p[1] * 2 eq 1), anyOf(b eq -1, b eq -2))
            val lines = notUnique(s.solveUnique(p))
            assertEquals("The solution is not unique: 1 of the 2 terms asked about differs between two solutions.", lines[0])
            assertContains(listOf("  p_1 = 1 or 1/2", "  p_1 = 1/2 or 1"), lines[1]); assertEquals(2, lines.size)
            assertContains(listOf("  b = -1 or -2", "  b = -2 or -1"), notUnique(s.solveUnique(b))[1])   // Z3's own text is 255 and 254
        }
    }
}
