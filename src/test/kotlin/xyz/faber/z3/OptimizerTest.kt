package xyz.faber.z3

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.milliseconds

class OptimizerTest {
    @Test fun `minimise an integer programme and read the optimum from the model`() {
        z3 {
            val opt = optimizer(); val hired = int.list("hired", rotaPatterns.size)
            opt.add(hired.map { it ge 0 })
            for ((day, people) in rotaNeed.withIndex()) opt.add(hired.filterIndexed { p, _ -> day in rotaPatterns[p] }.sum() eq people)
            val total = hired.sum()
            opt.minimize(total)
            assertEquals(staffings(rotaPatterns, rotaNeed).minOf { it.sum() }, assertIs<Sat>(opt.solve()).model.int(total))
        }
    }

    @Test fun `objectives are lexicographic in call order, and soft constraints weigh in`() {
        z3 {
            val x by int; val y by int
            val a = optimizer(); a.add(x ge 0, y ge 0, x + y le 10); a.maximize(x); a.maximize(y)
            val ma = a.solve().modelOrThrow(); assertEquals(10, ma.int(x)); assertEquals(0, ma.int(y))
            val b = optimizer(); b.add(x ge 0, y ge 0, x + y le 10); b.maximize(y); b.maximize(x)
            val mb = b.solve().modelOrThrow(); assertEquals(0, mb.int(x)); assertEquals(10, mb.int(y))
            val c = optimizer(); c.add(x ge 0, x le 10); c.soft(x eq 3, weight = 1); c.soft(x eq 7, weight = 5)
            assertEquals(7, c.solve().modelOrThrow().int(x))
        }
    }

    @Test fun `unbounded and strict optima are their own outcomes`() {
        z3 {
            val x by int; val y by int; val r by real
            val up = optimizer(); up.add(x ge 0); up.maximize(x)
            val unbounded = assertIs<Unbounded>(up.solve())
            assertEquals(x, unbounded.objective); assertFailsWith<NoModelException> { unbounded.modelOrThrow() }

            val strict = optimizer(); strict.add(r lt 5); strict.maximize(r)
            val na = assertIs<NotAttained>(strict.solve())
            assertEquals(5.0, na.limit); assertEquals(Rational(5), na.exactLimit); assertEquals(r, na.objective)

            val thenObjective = optimizer(); thenObjective.add(r lt 5, y ge 0); thenObjective.maximize(r); thenObjective.minimize(y)
            assertEquals(5.0, assertIs<NotAttained>(thenObjective.solve()).limit)
            val thenSoft = optimizer(); thenSoft.add(r lt 5, y ge 0); thenSoft.maximize(r); thenSoft.soft(y eq 3)
            assertEquals(5.0, assertIs<NotAttained>(thenSoft.solve()).limit)

            val irrational = optimizer(); irrational.add(r * r le 2); irrational.maximize(r)
            assertEquals(1.4142135623730951, assertIs<Sat>(irrational.solve()).model.double(r), 1e-9)
            val irrationalLimit = optimizer(); irrationalLimit.add(r * r lt 2); irrationalLimit.maximize(r)
            val limit = assertIs<NotAttained>(irrationalLimit.solve())           // a strict bound at an irrational number must not throw
            assertEquals(1.4142135623730951, limit.limit, 1e-9); assertEquals(null, limit.exactLimit)
            val low = optimizer(); low.add(r ge 2, r le 7); low.minimize(r)
            assertEquals(Rational(2), low.solve().modelOrThrow()[r])
        }
    }

    @Test fun `a small irrational limit keeps its significant digits`() {
        z3 {
            val r by real
            val opt = optimizer(); opt.add(r * r lt 2); opt.maximize(r / BigDecimal("1E+20"))
            val out = assertIs<NotAttained>(opt.solve())
            assertEquals(1.4142135623730951e-20, out.limit, 1e-34); assertEquals(null, out.exactLimit)   // with 17 decimal places the limit read as 0.0
        }
    }

    @Test fun `a bit-vector objective follows the signedness of its type`() {
        z3 {
            val v by int8; val u by uint8
            val a = optimizer(); a.add(v le 5); a.maximize(v)
            assertEquals(5.toByte(), a.solve().modelOrThrow()[v])                // raw Z3 answers -1 (255 unsigned)
            val b = optimizer(); b.add(v ge (-5).toByte()); b.minimize(v)
            assertEquals((-5).toByte(), b.solve().modelOrThrow()[v])
            val c = optimizer(); c.add(u le 200u); c.maximize(u)
            assertEquals(200.toUByte(), c.solve().modelOrThrow()[u])
        }
    }

    @Test fun `misuse is loud`() {
        val other = Z3()
        try {
            z3 {
                val x by int
                val empty = optimizer(); empty.add(x ge 0)
                assertFailsWith<IllegalStateException> { empty.solve() }           // no objective, no soft constraint
                val opt = optimizer()
                assertFailsWith<IllegalArgumentException> { opt.minimize(other.int("f")) }
                assertFailsWith<IllegalArgumentException> { opt.maximize(other.int8("g")) }
                assertFailsWith<IllegalArgumentException> { opt.soft(other.bool("h")) }
                assertFailsWith<IllegalArgumentException> { opt.minimize(other.real("fr")) }
                opt.maximize(x)
                assertFailsWith<IllegalArgumentException> { opt.solve(other.bool("h2")) }
            }
        } finally { other.close() }
    }

    @Test fun `an assumption holds for one optimisation only`() {
        z3 {
            val x by int
            val o = optimizer(); o.add(x ge 0, x le 10); o.maximize(x)
            assertEquals(3, o.solve(x le 3).modelOrThrow().int(x)); assertEquals(10, o.solve().modelOrThrow().int(x))
        }
    }

    @Test fun `objectives respect scopes, and unsat and unknown pass through`() {
        z3 {
            val x by int
            val opt = optimizer(); opt.add(x ge 0, x le 10)
            assertEquals(10, opt.scoped { opt.maximize(x); opt.solve().modelOrThrow().int(x) })
            opt.minimize(x)
            assertEquals(0, opt.solve().modelOrThrow().int(x))                   // the scoped maximise is gone
            assertIs<Unsat>(opt.scoped { opt.add(x gt 10); opt.solve() })
            val hard = optimizer(); hard.add(hardUnsat()); hard.minimize(x)
            assertIs<Unknown>(hard.solve(timeout = 100.milliseconds))
        }
    }

    @Test fun `objectives and soft constraints registered on the raw optimizer count`() {
        z3 {
            val x by int
            val adopted = ctx.mkOptimize(); adopted.Add(ctx.mkLe(x.raw, ctx.mkInt(10)))
            val handle = adopted.MkMaximize(x.raw)
            assertIs<Sat>(Z3Optimizer(this, adopted).solve()); assertEquals("10", handle.value.toString())
            val soft = optimizer(); soft.add(x ge 0, x le 10); soft.raw.AssertSoft((x eq 3).raw, 1, "")
            assertEquals(3, soft.solve().modelOrThrow().int(x))
        }
    }

    @Test fun `a scope takes its objectives and soft constraints with it and leaves the outer ones`() {
        z3 {
            val x by int; val y by int
            val opt = optimizer(); opt.add(x ge 0, y ge 0, y le 10)
            assertEquals(10, opt.scoped { opt.maximize(y); opt.solve().modelOrThrow().int(y) })
            assertFailsWith<IllegalStateException> { opt.solve() }               // the scoped objective is gone: nothing is left to optimise
            assertEquals(4, opt.scoped { opt.soft(y eq 4); opt.solve().modelOrThrow().int(y) })
            assertFailsWith<IllegalStateException> { opt.solve() }               // and so is the scoped soft constraint
            opt.maximize(x)
            assertEquals(x, assertIs<Unbounded>(opt.solve()).objective)          // x, not the y of the dropped scope
            val outer = optimizer(); outer.add(x ge 0); outer.maximize(x)
            assertEquals(5, outer.scoped { outer.add(x le 5); outer.solve().modelOrThrow().int(x) })
            // The objective from before the scope is still registered here, not only in Z3: a forgotten one would be a plain Sat.
            assertEquals(x, assertIs<Unbounded>(outer.solve()).objective)
        }
    }

    @Test fun `an optimizer names the labelled constraints of a conflict`() {
        z3 {
            val x by int
            val opt = optimizer(); opt.add("x is small", x lt 2); opt.add("x is large", x gt 3); opt.minimize(x)
            val out = assertIs<Unsat>(opt.solve())
            assertEquals(setOf("x is small", "x is large"), out.core.toSet()); assertEquals(false, out.coreIsPartial)
            val raw = ctx.mkOptimize(); raw.Add(ctx.mkGt(x.raw, ctx.mkInt(100)))
            val adopted = Z3Optimizer(this, raw); adopted.add("x is small", x lt 2); adopted.minimize(x)
            assertEquals(Unsat(listOf("x is small"), true), adopted.solve())    // what the raw optimizer came with has no label
        }
    }

    @Test fun `soft constraints of different groups are optimised group by group`() {
        z3 {
            val x by int
            val opt = optimizer(); opt.add(x ge 0, x le 10)
            opt.soft(x eq 3, weight = 1, group = "first"); opt.soft(x eq 7, weight = 5, group = "second")
            assertEquals(3, opt.solve().modelOrThrow().int(x))                   // in one group the weight of 5 would win
        }
    }

    @Test fun `unbounded and strict optima on the minimise side and in a later objective`() {
        z3 {
            val x by int; val y by int; val r by real
            val down = optimizer(); down.add(x le 0); down.minimize(x)
            assertEquals(x, assertIs<Unbounded>(down.solve()).objective)
            val strict = optimizer(); strict.add(r gt 5); strict.minimize(r)
            val na = assertIs<NotAttained>(strict.solve())
            assertEquals(5.0, na.limit); assertEquals(Rational(5), na.exactLimit); assertEquals(r, na.objective)
            val thenObjective = optimizer(); thenObjective.add(r gt 5, y ge 0); thenObjective.minimize(r); thenObjective.minimize(y)
            assertEquals(5.0, assertIs<NotAttained>(thenObjective.solve()).limit)
            val second = optimizer(); second.add(x le 10); second.maximize(x); second.maximize(y)
            assertEquals(y, assertIs<Unbounded>(second.solve()).objective)       // the first objective is bounded, the second is not
        }
    }

    @Test fun `an optimizer that gives up says why`() {
        z3 {
            val x by int
            val hard = optimizer(); hard.add(hardUnsat()); hard.minimize(x)
            assertEquals(true, assertIs<Unknown>(hard.solve(timeout = 100.milliseconds)).reason.isNotEmpty())
        }
    }
}
