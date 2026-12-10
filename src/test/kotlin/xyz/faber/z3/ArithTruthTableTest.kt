package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertEquals

class ArithTruthTableTest {
    @Test fun `integer operators and real division agree with Kotlin on a grid`() {
        z3 {
            val m = emptyModel()
            val grid = listOf(-7, -2, -1, 0, 1, 2, 7)
            // A number operand becomes a term and goes to the operator on two terms, so each row reads that operator too.
            for (a in grid) for (b in grid) {
                val x = int.of(a); val y = int.of(b)
                assertEquals(a + b, m.int(x + b)); assertEquals(a + b, m.int(a + y))
                assertEquals(a - b, m.int(x - b)); assertEquals(a - b, m.int(a - y))
                assertEquals(a * b, m.int(x * b)); assertEquals(a * b, m.int(a * y)); assertEquals(-a, m.int(-x))
                assertEquals(a == b, m[x eq b]); assertEquals(a != b, m[x neq b])
                assertEquals(a < b, m[x lt b]); assertEquals(a <= b, m[x le b]); assertEquals(a > b, m[x gt b]); assertEquals(a >= b, m[x ge b])
                assertEquals(a in -1..b, m[x inRange -1..b])
                if (b != 0) {
                    val r = Math.floorMod(a, Math.abs(b))                     // Euclidean remainder: 0 <= r < |b|
                    assertEquals(r, m.int(x.emod(b))); assertEquals((a - r) / b, m.int(x.ediv(b)))
                    assertEquals(a / b, m.int(x.tdiv(b))); assertEquals(a % b, m.int(x.trem(b)))
                    // Division is the one operator that Real terms do not share with Int terms.
                    val q = Rational(a.toLong(), b.toLong())
                    assertEquals(q, m[real.of(a) / b]); assertEquals(q, m[a / real.of(b)])
                }
            }
        }
    }
}
