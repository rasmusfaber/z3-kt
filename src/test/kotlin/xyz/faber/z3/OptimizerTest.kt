package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class OptimizerTest {
    @Test fun `unbounded and strict optima are their own outcomes`() {
        z3 {
            val x by int; val y by int; val r by real
            val down = optimizer(); down.add(x le 0); down.minimize(x)
            assertIs<Unbounded>(down.solve())
            val second = optimizer(); second.add(x le 10); second.maximize(x); second.maximize(y)
            assertEquals(y, assertIs<Unbounded>(second.solve()).objective)       // the first objective is bounded, the second is not

            // Once a later objective exists, only one bound of the handle shows that the optimum is strict: the upper bound
            // for a maximum, the lower bound for a minimum.
            val below = optimizer(); below.add(r lt 5, y ge 0); below.maximize(r); below.minimize(y)
            assertEquals(5.0, assertIs<NotAttained>(below.solve()).limit)
            val above = optimizer(); above.add(r gt 5, y ge 0); above.minimize(r); above.minimize(y)
            assertEquals(5.0, assertIs<NotAttained>(above.solve()).limit)
            val irrational = optimizer(); irrational.add(r * r lt 2); irrational.maximize(r)
            // Z3 prints this bound with (root-obj ...), which contains "oo".
            assertEquals(1.4142135623730951, assertIs<NotAttained>(irrational.solve()).limit, 1e-9)
        }
    }

    @Test fun `a bit-vector objective follows the signedness of its type`() {
        z3 {
            val v by int8; val u by uint8
            val signed = optimizer(); signed.minimize(v)
            assertEquals(Byte.MIN_VALUE, signed.solve().modelOrThrow()[v])       // in Z3's own, unsigned order the least is 0
            val unsigned = optimizer(); unsigned.maximize(u)
            assertEquals(UByte.MAX_VALUE, unsigned.solve().modelOrThrow()[u])    // shifted as a signed one is, the greatest would be 127
        }
    }

    @Test fun `an assumption bounds the optimum`() {
        z3 {
            val x by int
            val o = optimizer(); o.add(x ge 0, x le 10); o.maximize(x)
            assertEquals(3, o.solve(x le 3).modelOrThrow().int(x))
        }
    }

    @Test fun `a scope takes its objectives with it and leaves the outer ones`() {
        z3 {
            val x by int; val y by int
            val opt = optimizer(); opt.add(x ge 0, y ge 0, y le 10)
            assertEquals(10, opt.scoped { opt.maximize(y); opt.solve().modelOrThrow().int(y) })
            opt.maximize(x)
            assertEquals(x, assertIs<Unbounded>(opt.solve()).objective)          // x, not the y of the dropped scope
            assertEquals(5, opt.scoped { opt.add(x le 5); opt.solve().modelOrThrow().int(x) })
            // The objective from before the scope is still registered here, not only in Z3: a forgotten one would be a plain Sat.
            assertEquals(x, assertIs<Unbounded>(opt.solve()).objective)
        }
    }
}
