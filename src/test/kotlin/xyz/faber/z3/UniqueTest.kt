package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class UniqueTest {
    @Test fun `uniqueness is relative to the listed terms`() {
        z3 {
            val s = solver(); val x by int; val y by int
            s.add(x + y eq 10, x ge 0, y ge 0)
            assertIs<Unique>(s.solveUnique(x + y))
            assertIs<Ambiguous>(s.solveUnique(x + y, x))                        // on the same solver: the first call left nothing behind
        }
    }

    @Test fun `three moving points are met by one moving point only`() {
        // Built backwards from the solution: a point that starts at `start` and moves with `velocity` meets target i at
        // times[i], so a target with velocity w starts at start + times[i] * (velocity - w).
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

    @Test fun `a term the constraints do not mention is not unique`() {
        z3 {
            val s = solver(); val x by int; val free by int
            s.add(x eq 1)                                                       // the model has no entry for free
            assertIs<Ambiguous>(s.solveUnique(free))
        }
    }

    @Test fun `a check that gives up after a solution was found proves nothing`() {
        z3 {
            val s = solver(); val p by bool
            s.add(anyOf(p, hardUnsat()))                                       // p = true is found at once; refuting everything else is slow
            assertFailsWith<IncompleteEnumerationException> { s.solutions(p, limit = 5, timeout = 100.milliseconds) }   // not a list of one, which would count as complete
            assertIs<Undecided>(s.solveUnique(p, timeout = 100.milliseconds))  // not Unique, and not Unknown, as it is when the enumeration that threw left its scope open
        }
    }

    @Test fun `solutions lists the models that differ in the listed terms, up to the limit`() {
        z3 {
            val s = solver(); val x by int; val y by int
            s.add(x inRange 1..3, y inRange 0..1)
            assertEquals(listOf(1, 2, 3), s.solutions(x, limit = 4).map { it.int(x) }.sorted())   // three, not six: y is not listed; and not four: no model is listed twice
            assertEquals(6, s.solutions(x, y, limit = 10).size); assertEquals(2, s.solutions(x, limit = 2).size)
        }
    }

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

    @Test fun `solutions lists the models that differ in a vector's coordinates`() {
        z3 {
            val s = solver(); val v = int.vec("v", 2); val w = int.vec("w", 1)
            s.add(v[0] inRange 1..3, v[1] inRange 0..1, w[0] inRange 0..1)
            // Twelve: a form that left out a vector, a list or a coordinate would list fewer, and a list shorter than the limit counts as complete.
            assertEquals(12, s.solutions(v, w, limit = 20).size); assertEquals(12, s.solutions(v.terms, w.terms, limit = 20).size)
        }
    }

    /** The lines of what modelOrThrow says about an answer that is not unique. */
    private fun notUnique(answer: UniqueOutcome): List<String> =
        assertFailsWith<NotUniqueException> { answer.modelOrThrow() }.message.orEmpty().lines()

    @Test fun `an ambiguous answer names the terms that differ, with both values as the model reads them`() {
        z3 {
            val s = solver(); val p = real.vec("p", 2); val b by int8
            s.add(p[0] eq 1, anyOf(p[1] eq 1, p[1] * 2 eq 1), anyOf(b eq -1, b eq -2))
            val lines = notUnique(s.solveUnique(p))
            assertEquals(2, lines.size)                                         // p_0 does not differ and is not listed
            assertContains(listOf("  p_1 = 1 or 1/2", "  p_1 = 1/2 or 1"), lines[1])
            assertContains(listOf("  b = -1 or -2", "  b = -2 or -1"), notUnique(s.solveUnique(b))[1])   // Z3's own text is 255 and 254
        }
    }
}
