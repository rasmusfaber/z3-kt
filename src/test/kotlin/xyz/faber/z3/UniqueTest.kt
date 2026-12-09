package xyz.faber.z3

import com.microsoft.z3.Expr
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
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

    /** The two unknowns of [equations] as one vector: p = (1, 3) when [both]. */
    private fun Z3.point(s: Z3Solver, both: Boolean): RealVec {
        val p = real.vec("p", 2)
        s.add(p[0] + p[1] * 2 eq 7)
        if (both) s.add(p[0] * 3 - p[1] eq 0)
        return p
    }

    /** The lines of what modelOrThrow says about an answer that is not unique. */
    private fun notUnique(answer: UniqueOutcome): List<String> {
        val e = assertFailsWith<NotUniqueException> { answer.modelOrThrow() }
        assertSame(answer, e.outcome)
        return e.message.orEmpty().lines()
    }

    @Test fun `a vector, two vectors and lists of terms are asked about as their terms`() {
        z3 {
            val s = solver(); val p = point(s, both = true); val q = real.vec("q", 2)
            s.add(q eq p + p)
            val spread = assertIs<Unique>(s.solveUnique(p[0], p[1], q[0], q[1])).model[listOf(p, q)]
            assertEquals(listOf(listOf(Rational(1), Rational(3)), listOf(Rational(2), Rational(6))), spread)
            for (answer in listOf(s.solveUnique(p, q), s.solveUnique(q, p), s.solveUnique(p.terms, q.terms), s.solveUnique(p.terms + q.terms))) {
                assertEquals(spread, assertIs<Unique>(answer).model[listOf(p, q)])
            }
            assertEquals(spread[0], assertIs<Unique>(s.solveUnique(p)).model[p])
        }
        z3 {
            // Only the last coordinate of q is free: an answer that left out a vector, a list or a coordinate would be Unique.
            val s = solver(); val p = point(s, both = true); val q = real.vec("q", 2)
            s.add(q[0] eq 1)
            assertIs<Ambiguous>(s.solveUnique(p[0], p[1], q[0], q[1]))
            val answers = listOf(
                s.solveUnique(q), s.solveUnique(p, q), s.solveUnique(q, p), s.solveUnique(p, p, q),
                s.solveUnique(q.terms), s.solveUnique(p.terms, q.terms), s.solveUnique(q.terms, p.terms),
                s.solveUnique(listOf(p[0]), listOf(p[1]), q.terms),
            )
            for (answer in answers) {
                val ambiguous = assertIs<Ambiguous>(answer)
                assertEquals(ambiguous.first[p], ambiguous.second[p]); assertNotEquals(ambiguous.first[q[1]], ambiguous.second[q[1]])
            }
            assertIs<Unique>(s.solveUnique(p)); assertIs<Unique>(s.solveUnique(p.terms, listOf(q[0])))
            assertEquals(0, s.raw.numScopes)
        }
    }

    @Test fun `a vector together with a single term goes through terms`() {
        z3 {
            val s = solver(); val p = point(s, both = true); val t by int
            s.add(t inRange 4..5)
            assertIs<Unique>(s.solveUnique(p)); assertIs<Ambiguous>(s.solveUnique(p.terms + t))
            s.add(t neq 5)
            val model = assertIs<Unique>(s.solveUnique(p.terms + t)).model
            assertEquals(listOf(Rational(1), Rational(3)), model[p]); assertEquals(4, model.int(t))
        }
    }

    @Test fun `no terms at all is refused`() {
        z3 {
            val s = solver()
            assertFailsWith<IllegalArgumentException> { s.solveUnique(emptyList<IntTerm>()) }
            assertFailsWith<IllegalArgumentException> { s.solveUnique(emptyList<IntTerm>(), emptySet<BoolTerm>()) }
            assertFailsWith<IllegalArgumentException> { s.solutions(emptyList<IntTerm>(), limit = 3) }
            assertEquals(0, s.raw.numScopes)
        }
    }

    @Test fun `vectors and lists of another Z3 are rejected`() {
        val other = Z3()
        try {
            z3 {
                val s = solver(); val v = int.vec("v", 2); val foreign = other.int.vec("f", 2)
                assertFailsWith<IllegalArgumentException> { s.solveUnique(foreign) }
                assertFailsWith<IllegalArgumentException> { s.solveUnique(v, foreign) }
                assertFailsWith<IllegalArgumentException> { s.solveUnique(v.terms, foreign.terms) }
                assertFailsWith<IllegalArgumentException> { s.solutions(v, foreign, limit = 1) }
                assertFailsWith<IllegalArgumentException> { s.solutions(foreign.terms, limit = 1) }
                assertEquals(0, s.raw.numScopes)
            }
        } finally { other.close() }
    }

    @Test fun `a term and a vector of a closed Z3 are rejected by the library's own check`() {
        val escaped = z3 { int.vec("e", 2) }
        z3 {
            val s = solver(); val x by int
            val refused = listOf(
                assertFailsWith<IllegalArgumentException> { s.solveUnique(escaped[0]) },
                assertFailsWith<IllegalArgumentException> { s.solveUnique(x, escaped[0]) },
                assertFailsWith<IllegalArgumentException> { s.solveUnique(escaped) },
                assertFailsWith<IllegalArgumentException> { s.solveUnique(escaped.terms) },
                assertFailsWith<IllegalArgumentException> { s.solutions(escaped[0], limit = 1) },
                assertFailsWith<IllegalArgumentException> { s.solutions(escaped, limit = 1) },
                assertFailsWith<IllegalArgumentException> { s.solutions(escaped.terms, limit = 1) },
            )
            for (e in refused) assertContains(e.message.orEmpty(), "another Z3")   // and not Z3's "Context closed"
            assertEquals(0, s.raw.numScopes)
        }
    }

    @Test fun `the timeout of a call holds for vectors and lists too`() {
        z3 {
            val s = solver(); val v = int.vec("v", 2)
            s.add(hardUnsat())                                                  // without a timeout the check ends in Unsat, much later
            assertIs<Unknown>(s.solveUnique(v, timeout = 200.milliseconds))
            assertIs<Unknown>(s.solveUnique(v.terms, timeout = 200.milliseconds))
            assertFailsWith<IncompleteEnumerationException> { s.solutions(v, limit = 5, timeout = 200.milliseconds) }
            assertFailsWith<IncompleteEnumerationException> { s.solutions(v.terms, limit = 5, timeout = 200.milliseconds) }
        }
    }

    @Test fun `a term named twice is asked about once`() {
        z3 {
            val s = solver(); val v = int.vec("v", 2)
            s.add(v[0] eq 1, v[1] inRange 2..3)
            val once = notUnique(s.solveUnique(v))
            assertEquals("The solution is not unique: 1 of the 2 terms asked about differs between two solutions.", once[0])
            val twice = listOf(
                s.solveUnique(v, v), s.solveUnique(v.terms, v.terms), s.solveUnique(v.terms + v[1]),
                s.solveUnique(v[0], v[1], v[1], v[0]),
            )
            for (answer in twice) {
                val lines = notUnique(answer)
                assertEquals(once[0], lines[0]); assertEquals(2, lines.size)
            }
            assertEquals(2, s.solutions(v, v, limit = 10).size); assertEquals(2, s.solutions(v.terms + v.terms, limit = 10).size)
            s.add(v[1] eq 2)
            assertEquals(listOf(1, 2), assertIs<Unique>(s.solveUnique(v, v)).model.ints(v.terms))
            assertEquals(listOf(1, 2), assertIs<Unique>(s.solveUnique(v.terms + v.terms)).model.ints(v.terms))
        }
    }

    @Test fun `solutions lists the models that differ in a vector's coordinates`() {
        z3 {
            val s = solver(); val v = int.vec("v", 2); val w = int.vec("w", 1); val spare by int
            s.add(v[0] inRange 1..3, v[1] inRange 0..1, w[0] inRange 0..1, spare inRange 0..9)
            val all = s.solutions(v, limit = 10).map { it.ints(v.terms) }
            assertEquals(6, all.size); assertEquals(6, all.toSet().size)        // six, not 120: w and spare are not listed
            assertEquals(all.toSet(), s.solutions(v[0], v[1], limit = 10).map { it.ints(v.terms) }.toSet())
            assertEquals(all.toSet(), s.solutions(v.terms, limit = 10).map { it.ints(v.terms) }.toSet())
            assertEquals(12, s.solutions(v, w, limit = 20).size); assertEquals(12, s.solutions(v.terms, w.terms, limit = 20).size)
            assertEquals(2, s.solutions(v, limit = 2).size); assertEquals(2, s.solutions(v.terms, limit = 2).size)
            assertEquals(0, s.raw.numScopes)
        }
    }

    @Test fun `modelOrThrow gives the model of a unique answer`() {
        z3 {
            val s = solver(); val p = point(s, both = true)
            assertEquals(listOf(Rational(1), Rational(3)), s.solveUnique(p).modelOrThrow()[p])
            val unique = assertIs<Unique>(s.solveUnique(p))
            assertSame(unique.model, unique.modelOrThrow())
        }
    }

    @Test fun `modelOrThrow on unsat and unknown throws NoModelException, through either static type`() {
        for (outcome in listOf(Unsat(listOf("x is small"), false), Unknown("timeout"))) {
            val asUnique: UniqueOutcome = outcome; val asOpt: OptOutcome = outcome
            val fromMember = assertFailsWith<NoModelException> { asUnique.modelOrThrow() }
            val fromExtension = assertFailsWith<NoModelException> { asOpt.modelOrThrow() }
            assertEquals(outcome, fromMember.outcome); assertEquals(outcome, fromExtension.outcome)
            assertEquals(fromExtension.message, fromMember.message)
        }
        // With the class itself as the static type both apply, and the member is the one called.
        assertFailsWith<NoModelException> { Unsat(emptyList(), true).modelOrThrow() }
        assertFailsWith<NoModelException> { Unknown("timeout").modelOrThrow() }
        z3 {
            val s = solver(); val x by int
            s.add(x gt 3, x lt 2)
            assertFailsWith<NoModelException> { s.solveUnique(x).modelOrThrow() }
        }
    }

    @Test fun `an ambiguous answer names the terms that differ and prints no model`() {
        z3 {
            val s = solver(); val p = real.vec("p", 2)
            s.add(p[0] eq 1, anyOf(p[1] eq 1, p[1] * 2 eq 1))
            val ambiguous = assertIs<Ambiguous>(s.solveUnique(p))
            val lines = notUnique(ambiguous)
            assertEquals("The solution is not unique: 1 of the 2 terms asked about differs between two solutions.", lines[0])
            assertContains(listOf("  p_1 = 1 or 1/2", "  p_1 = 1/2 or 1"), lines[1]); assertEquals(2, lines.size)
            val message = lines.joinToString("\n")
            assertFalse(ambiguous.first.toString() in message); assertFalse(ambiguous.second.toString() in message)

            val two = notUnique(s.solveUnique(p[1], p[0], p[1] + 1))
            assertEquals("The solution is not unique: 2 of the 3 terms asked about differ between two solutions.", two[0])
            assertEquals(listOf("  p_1 = ", "  (+ p_1 1.0) = "), two.drop(1).map { it.substringBefore("= ") + "= " })   // in the order asked
            val single = notUnique(s.solveUnique(p[1]))
            assertEquals("The solution is not unique: the term asked about differs between two solutions.", single[0])
            assertContains(listOf("  p_1 = 1 or 1/2", "  p_1 = 1/2 or 1"), single[1]); assertEquals(2, single.size)
        }
    }

    @Test fun `an ambiguous answer lists five terms at most`() {
        z3 {
            val s = solver(); val xs = int.list("x", 8)
            s.add(xs.drop(1).map { it eq xs[0] })                              // all equal, so two solutions differ in every one
            val lines = notUnique(s.solveUnique(xs))
            assertEquals("The solution is not unique: 8 of the 8 terms asked about differ between two solutions.", lines[0])
            assertEquals(List(5) { "  x_$it = " }, lines.subList(1, 6).map { it.substringBefore("= ") + "= " })
            assertEquals("  and 3 more", lines[6]); assertEquals(7, lines.size)
            assertEquals("  and 1 more", notUnique(s.solveUnique(xs.take(6))).last())
            assertEquals(6, notUnique(s.solveUnique(xs.take(5))).size)          // five are listed in full, with nothing after them
        }
    }

    @Test fun `a long term or value takes one line of the message, cut short`() {
        z3 {
            val s = solver(); val xs = int.list("x", 60); val total = xs.sum()
            assertContains(total.toString(), "\n")                              // Z3 prints a sum this long over several lines
            s.add(xs[0] inRange 0..1); s.add(xs.drop(1).map { it eq 0 })
            val long = notUnique(s.solveUnique(total))
            assertEquals(2, long.size); assertTrue(long[1].startsWith("  (+ x_0 x_1 x_2 "), long[1])
            assertContains(listOf("... = 0 or 1", "... = 1 or 0"), long[1].takeLast(12)); assertEquals(2 + 80 + 9, long[1].length)

            val named = int("two\nlines"); val large by int; val googol = BigInteger.TEN.pow(100)
            s.add(named eq xs[0], large - xs[0] eq googol)
            assertContains(listOf("  |two lines| = 0 or 1", "  |two lines| = 1 or 0"), notUnique(s.solveUnique(named))[1])
            val cut = "1" + "0".repeat(76) + "..."                              // the first 77 of 101 digits
            // Both values are cut before the digit that tells them apart, and the line says so instead of showing one text twice.
            assertEquals(listOf("  large = $cut (the two values differ beyond what is shown)"), notUnique(s.solveUnique(large)).drop(1))
        }
    }

    @Test fun `a value in the message is printed as the model reads it, or as Z3 prints it when it has no reading`() {
        z3 {
            val s = solver(); val b by int8; val u by uint8
            s.add(anyOf(b eq -1, b eq -2), u eq b.toUnsigned())
            assertContains(listOf("  b = -1 or -2", "  b = -2 or -1"), notUnique(s.solveUnique(b))[1])   // Z3's own text is 255 and 254
            assertContains(listOf("  u = 255 or 254", "  u = 254 or 255"), notUnique(s.solveUnique(u))[1])
            val nl = solver(); val r by real
            nl.add(r * r eq 2)
            val irrational = notUnique(nl.solveUnique(r))                       // model[r] throws for the square root of 2
            assertEquals(2, irrational.size); assertTrue(irrational[1].startsWith("  r = (root-obj "), irrational[1])
            // An irrational value that both solutions have does not differ, though Z3 writes it as two expressions.
            val x by int
            nl.add(r gt 0, x inRange 0..1)
            val shared = notUnique(nl.solveUnique(r, x))
            assertEquals("The solution is not unique: 1 of the 2 terms asked about differs between two solutions.", shared[0])
            assertContains(listOf("  x = 0 or 1", "  x = 1 or 0"), shared[1]); assertEquals(2, shared.size)
        }
    }

    @Test fun `a term whose two values Z3 does not compare is not said to differ`() {
        z3 {
            val nl = solver(); val r by real; val x by int
            nl.add(r * r eq 2, r gt 0, x inRange 0..1)
            // Z3 leaves the floor of an irrational value unevaluated, and with it the question whether two such floors are equal.
            val floors = listOf(r.floor(), r.floor() + 1)
            val ambiguous = assertIs<Ambiguous>(nl.solveUnique(floors + x))
            val lines = notUnique(ambiguous)
            assertEquals("The solution is not unique: 1 of the 3 terms asked about differs between two solutions.", lines[0])
            assertContains(listOf("  x = 0 or 1", "  x = 1 or 0"), lines[1]); assertEquals(2, lines.size)
            // With no term known to differ there is nothing to list, and the answer keeps the sentence of one made by hand.
            assertNull(differences(ambiguous, floors))
        }
    }

    @Test fun `making the message never fails solveUnique`() {
        class Own(z3: Z3, override val raw: Expr<*>, val printed: Boolean = true) : Term<Nothing>(z3) {
            override fun wrap(raw: Expr<*>): Own = Own(z3, raw, printed)
            override fun read(model: Z3Model): Nothing = TODO()                 // an Error, not an Exception
            override fun toString(): String = if (printed) super.toString() else TODO()
        }
        z3 {
            val s = solver(); val x by int
            s.add(x inRange 1..2)
            val unread = notUnique(s.solveUnique(Own(this, x.raw)))             // the value is shown as Z3 prints it
            assertContains(listOf("  x = 1 or 2", "  x = 2 or 1"), unread[1]); assertEquals(2, unread.size)
            val unprinted = s.solveUnique(Own(this, x.raw, printed = false))    // no text can be made at all
            assertEquals(notUnique(Ambiguous(emptyModel(), emptyModel())), notUnique(unprinted))
            assertEquals(0, s.raw.numScopes)
        }
    }

    @Test fun `an undecided answer says uniqueness is not proven`() {
        z3 {
            val undecided = Undecided(emptyModel(), "timeout")
            val lines = notUnique(undecided)
            assertEquals(1, lines.size); assertContains(lines[0], "not proven"); assertContains(lines[0], "timeout")
        }
    }

    @Test fun `an ambiguous answer made by hand has a message without the list`() {
        z3 {
            val s = solver(); val x by int
            s.add(x inRange 1..2)
            val made = assertIs<Ambiguous>(s.solveUnique(x)); val (first, second) = made
            val byHand = Ambiguous(first, second)
            val lines = notUnique(byHand)
            assertEquals(1, lines.size); assertContains(lines[0], "not unique")
            assertEquals(1, notUnique(made.copy()).size)                        // a copy is made by hand too
            // What the library keeps for its message is no part of the value.
            assertEquals(made, byHand); assertEquals(made.hashCode(), byHand.hashCode())
            assertEquals("Ambiguous(first=$first, second=$second)", made.toString())
        }
    }

    @Test fun `modelOrThrow still throws NotUniqueException after the block has ended`() {
        val escaped = z3 {
            val s = solver(); val x by int; val y by int
            s.add(x eq 1, y inRange 2..3)
            s.solveUnique(x, y)
        }
        val lines = notUnique(escaped)
        assertEquals("The solution is not unique: 1 of the 2 terms asked about differs between two solutions.", lines[0])
        assertContains(listOf("  y = 2 or 3", "  y = 3 or 2"), lines[1]); assertEquals(2, lines.size)
    }

    @Test fun `an answer without an optimum still throws NoModelException after the block has ended`() {
        val (unbounded, notAttained) = z3 {
            val x by int; val r by real
            val up = optimizer(); up.add(x ge 0); up.maximize(x)
            val strict = optimizer(); strict.add(r lt 5); strict.maximize(r)
            up.solve() to strict.solve()
        }
        assertEquals("Unbounded: the objective has no bound, so there is no optimum.", assertFailsWith<NoModelException> { unbounded.modelOrThrow() }.message)
        val message = assertFailsWith<NoModelException> { notAttained.modelOrThrow() }.message.orEmpty()
        assertTrue(message.startsWith("NotAttained: the objective approaches 5 "), message)
    }

    @Test fun `the message of NoModelException says what happened and prints no model`() {
        z3 {
            val x by int; val r by real
            val plain = solver(); plain.add(x gt 3, x lt 2)
            val noModel = "Unsat: the constraints and assumptions cannot all hold."
            assertEquals(noModel, assertFailsWith<NoModelException> { plain.solve().modelOrThrow() }.message)
            val assumed = solver(); assumed.add(x gt 3)                         // can hold; it is the assumption that cannot hold with it
            assertEquals(noModel, assertFailsWith<NoModelException> { assumed.solve(x lt 2).modelOrThrow() }.message)
            val labelled = solver(); labelled.add("x is small", x lt 2); labelled.add("x is large", x gt 3)
            val unsat = assertFailsWith<NoModelException> { labelled.solveUnique(x).modelOrThrow() }.message.orEmpty()
            assertTrue(unsat.startsWith("$noModel The labelled constraints involved: "), unsat)
            assertContains(unsat, "x is small"); assertContains(unsat, "x is large")
            assertEquals("Unknown: Z3 gave up with the reason \"timeout\".", NoModelException(Unknown("timeout")).message)

            val up = optimizer(); up.add(x ge 0); up.maximize(x)
            val unbounded = assertIs<Unbounded>(up.solve())
            val strict = optimizer(); strict.add(r lt 5); strict.maximize(r)
            val notAttained = assertIs<NotAttained>(strict.solve())
            val noOptimum = listOf(unbounded to unbounded.model, notAttained to notAttained.model).map { (outcome, model) ->
                val message = assertFailsWith<NoModelException> { outcome.modelOrThrow() }.message.orEmpty()
                assertEquals(1, message.lines().size); assertFalse(model.toString() in message, message)
                message
            }
            assertTrue(noOptimum[0].startsWith("Unbounded: the objective x "), noOptimum[0])
            assertTrue(noOptimum[1].startsWith("NotAttained: the objective r approaches 5 "), noOptimum[1])

            val total = int.list("x", 60).sum()                                 // Z3 prints a sum this long over several lines
            val wide = optimizer(); wide.maximize(total)
            val long = assertFailsWith<NoModelException> { wide.solve().modelOrThrow() }.message.orEmpty()
            assertContains(total.toString(), "\n"); assertEquals(1, long.lines().size, long)
            assertTrue(long.startsWith("Unbounded: the objective (+ x_0 x_1 x_2 ") && long.endsWith("... has no bound, so there is no optimum."), long)
        }
    }
}
