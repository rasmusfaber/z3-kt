package xyz.faber.z3.examples

import xyz.faber.z3.*
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Twelve small tasks, each from another corner of the library. The four programs of Programs.kt are in ProgramsTest. */
class ExamplesTest {
    @Test fun `sudoku`() {
        // The grid and its solution from the Wikipedia article "Sudoku".
        val givens = listOf("53..7....", "6..195...", ".98....6.", "8...6...3", "4..8.3..1", "7...2...6", ".6....28.", "...419..5", "....8..79")
        val solution = listOf("534678912", "672195348", "198342567", "859761423", "426853791", "713924856", "961537284", "287419635", "345286179")
        z3 {
            val s = solver(); val cells = int.grid("c", 9, 9)
            s.add(cells.flatten().map { it inRange 1..9 })
            for (i in 0 until 9) {
                s.add(distinct(cells[i]), distinct(cells.map { row -> row[i] }))
                s.add(distinct(List(9) { k -> cells[i / 3 * 3 + k / 3][i % 3 * 3 + k % 3] }))   // box i, its cells counted by k
            }
            for ((r, row) in givens.withIndex()) for ((c, given) in row.withIndex()) if (given != '.') s.add(cells[r][c] eq given.digitToInt())
            val all = cells.flatten()
            val unique = assertIs<Unique>(s.solveUnique(all.first(), *all.drop(1).toTypedArray()))
            val solved: List<List<Int>> = cells.map { row -> unique.model.ints(row) }
            assertEquals(solution.map { row -> row.map { it.digitToInt() } }, solved)
        }
    }

    @Test fun `bit tricks`() {
        z3 {
            val x by int32; val y by int32; val u by uint32
            val signs = solver()                                                // x xor y is negative exactly when the signs differ
            signs.add(!((x xor y) lt 0).iff((x lt 0).xor(y lt 0)))
            assertIs<Unsat>(signs.solve())
            val signed = solver()
            signed.add(!(x + 1 gt x))
            assertEquals(Int.MAX_VALUE, signed.solve().modelOrThrow()[x])       // the one value where x + 1 wraps
            val unsigned = solver()
            unsigned.add(!(u + 1u gt u))
            assertEquals(UInt.MAX_VALUE, unsigned.solve().modelOrThrow()[u])
        }
    }

    data class Job(val duration: Int, val deadline: Int)
    data class Slot(val machine: Int, val start: Int)
    class SymSlot(val machine: IntTerm, val start: IntTerm) : Symbolic<Slot> {
        override fun read(model: Z3Model) = Slot(model.int(machine), model.int(start))
    }

    // Five jobs on two machines, one job at a time on each: finish the last job as early as possible, then let as few as possible miss their deadline.
    @Test fun `scheduling`() {
        val jobs = listOf(Job(3, 4), Job(2, 2), Job(4, 9), Job(1, 3), Job(5, 6))
        val bestMakespan = (0 until (1 shl jobs.size)).minOf { onFirst ->      // every split of the jobs over two machines
            val (first, second) = jobs.withIndex().partition { onFirst shr it.index and 1 == 1 }
            maxOf(first.sumOf { it.value.duration }, second.sumOf { it.value.duration })
        }
        z3 {
            val opt = optimizer()
            val slots = jobs.indices.map { SymSlot(int("machine_$it"), int("start_$it")) }
            val ends = slots.zip(jobs) { slot, job -> slot.start + job.duration }
            val makespan by int
            for ((i, slot) in slots.withIndex()) {
                opt.add(slot.machine inRange 0..1, slot.start ge 0, ends[i] le makespan)
                for (j in 0 until i) opt.add(anyOf(slot.machine neq slots[j].machine, ends[i] le slots[j].start, ends[j] le slot.start))
            }
            val lateJobs = countTrue(ends.zip(jobs) { end, job -> end gt job.deadline })
            opt.minimize(makespan)
            opt.minimize(lateJobs)
            opt.soft(slots[0].machine eq 1)                                     // a preference: it costs nothing, the machines being alike
            val model = opt.solve().modelOrThrow()
            val schedule: List<Slot> = model[slots]

            val finish = schedule.zip(jobs) { slot, job -> slot.start + job.duration }
            assertEquals(bestMakespan, finish.max()); assertEquals(bestMakespan, model.int(makespan))
            assertEquals(finish.zip(jobs).count { (end, job) -> end > job.deadline }, model.int(lateJobs))
            assertEquals(1, schedule[0].machine)
            for (i in jobs.indices) for (j in 0 until i) {
                val apart = schedule[i].machine != schedule[j].machine || finish[i] <= schedule[j].start || finish[j] <= schedule[i].start
                assertTrue(apart, "jobs $i and $j overlap in $schedule")
            }
        }
    }

    @Test fun `debugging`() {
        z3 {
            val x by int; val y by int
            val s = solver()
            s.add("x is small", x lt 2); s.add("x is large", x gt 3); s.add("y is positive", y gt 0)
            val conflict = assertIs<Unsat>(s.solve())
            assertEquals(setOf("x is small", "x is large"), conflict.core.toSet()); assertEquals(false, conflict.coreIsPartial)

            // Keep what was not to blame and try replacements for "x is small", each in a scope of its own. The last is
            // hardUnsat(), a helper of this test suite in TestSupport.kt: the pigeonhole formula, which says that twelve
            // pigeons fit into eleven holes, one to a hole. It has no solution, and Z3 does not find that out in two seconds.
            val retry = solver()
            retry.add("x is large", x gt 3); retry.add("y is positive", y gt 0)
            val replacements = listOf("x below 2" to (x lt 2), "x below 5" to (x lt 5), "pigeons" to hardUnsat())
            val verdicts = replacements.map { (label, replacement) ->
                retry.scoped {
                    retry.add(label, replacement)
                    when (val outcome = retry.solve(timeout = 2.seconds)) {
                        is Sat -> "x = ${outcome.model.int(x)}"
                        is Unsat -> "conflicts with ${outcome.core - label}"
                        is Unknown -> "no answer in time"
                    }
                }
            }
            assertEquals(listOf("conflicts with [x is large]", "x = 4", "no answer in time"), verdicts)
        }
    }

    @Test fun `arrays, functions, quantifiers`() {
        z3 {
            val s = solver(); val mem by array(int, int); val f by function(int, int); val k by int
            s.add(forAll(int) { i -> mem[i] eq f(i) }, f(int.of(3)) eq 10)
            assertEquals(10, s.solve().modelOrThrow().int(mem[int.of(3)]))
            s.add(forAll(int) { i -> f(i) gt i }, !(mem[k] gt k))               // the negation of "mem[k] > k for every k"
            assertIs<Unsat>(s.solve())
        }
    }

    @Test fun `enumeration`() {
        z3 {
            val s = solver(); val x by int; val y by int; val z by int
            s.add(x ge 1, x le y, y le z, z le 30, x * x + y * y eq z * z)
            val triples = s.solutions(x, y, z, limit = 5).map { it.ints(listOf(x, y, z)) }
            assertEquals(5, triples.size); assertEquals(5, triples.toSet().size)
            for ((a, b, c) in triples) {
                assertTrue(a in 1..b && b <= c && c <= 30, "$a, $b, $c is out of range"); assertEquals(c * c, a * a + b * b)
            }
        }
    }

    @Test fun `strings`() {
        z3 {
            val s = solver(); val word by sortOf(ctx.stringSort)
            val letters = ctx.mkPlus(ctx.mkRange(ctx.mkString("a"), ctx.mkString("z")))
            val twoDigits = ctx.mkLoop(ctx.mkRange(ctx.mkString("0"), ctx.mkString("9")), 2, 2)
            s.addRaw(ctx.mkInRe(word.raw, ctx.mkConcat(letters, twoDigits)))
            s.addRaw(ctx.mkContains(word.raw, ctx.mkString("z3")))
            s.add(int.wrap(ctx.mkLength(word.raw)) eq 8)                        // a raw result, back in the library's style
            val text = s.solve().modelOrThrow()[word].string
            assertTrue(Regex("[a-z]+[0-9]{2}").matches(text), text); assertContains(text, "z3"); assertEquals(8, text.length)
        }
    }

    @Test fun `reals`() {
        z3 {
            val s = solver(); val r by real; val q by real; val n by int
            s.add(3 * r eq 1)
            s.add(n eq 2, q * q eq n.toReal(), q gt 0)                          // Int and Real mix only through toReal()
            val m = s.solve().modelOrThrow()
            assertEquals(Rational(1, 3), m[r])
            assertEquals(1.4142135623730951, m.double(q), 1e-9)
            assertFailsWith<ArithmeticException> { m[q] }                       // the square root of 2 has no exact Rational
        }
    }

    @Test fun `helpers`() {
        z3 {
            val s = solver(); val p = symPoint("p")
            val distanceTo = mapOf(Point(0, 0) to 7, Point(10, 0) to 11, Point(0, 10) to 9)
            for ((landmark, distance) in distanceTo) s.add(manhattan(p, SymPoint(int.of(landmark.x), int.of(landmark.y))) eq distance)
            assertEquals(Point(3, 4), assertIs<Unique>(s.solveUnique(p.x, p.y)).model[p])
        }
    }

    @Test fun `escape hatch`() {
        z3 {
            val nl = Z3Solver(this, ctx.mkTactic("qfnra-nlsat").solver); val r by real   // a raw solver, adopted
            val cube = real.wrap(ctx.mkPower(r.raw, ctx.mkReal(3)))                      // a raw result, wrapped: the library has no power
            nl.add(cube eq 2)
            nl.addRaw(ctx.mkGt(r.raw, ctx.mkReal(1)))                                    // a raw constraint
            val m = nl.solve().modelOrThrow()
            assertEquals(1.2599210498948732, m.double(r), 1e-9); assertEquals(Rational(2), m[cube])
        }
    }

    @Test fun `threads`() {
        val pool = Executors.newFixedThreadPool(8)
        val answers = try {
            (1..100).map { n ->
                pool.submit(Callable {
                    z3 {
                        val s = solver(); val x by int; val y by int
                        s.add(x + y eq 3 * n, x - y eq n)
                        s.solve().modelOrThrow().ints(listOf(x, y))
                    }
                })
            }.map { it.get() }
        } finally {
            pool.shutdown()
        }
        assertEquals((1..100).map { n -> listOf(2 * n, n) }, answers)
    }

    @Test fun `z3py port`() {
        z3 {
            val x by int; val y by int                                          // x, y = Ints('x y')
            val s = solver()                                                    // s = Solver()
            s.add(x gt 2, y lt 10, x + 2 * y eq 7, anyOf(x eq y, x.emod(3) eq 1))   // s.add(x > 2, y < 10, x + 2*y == 7, Or(x == y, x % 3 == 1))
            val m = s.solve().modelOrThrow()                                    // assert s.check() == sat; m = s.model()
            val a = m.int(x); val b = m.int(y)                                  // m[x].as_long(), m[y].as_long()
            assertTrue(a > 2, "x = $a"); assertTrue(b < 10, "y = $b"); assertEquals(7, a + 2 * b)
            assertTrue(a == b || a.mod(3) == 1, "x = $a, y = $b")               // z3py's % on integers is Z3's mod, never negative
        }
    }
}
