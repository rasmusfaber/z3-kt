package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertEquals

class ArithTruthTableTest {
    @Test fun `integer and real operators agree with Kotlin on a grid`() {
        z3 {
            val m = emptyModel()
            val grid = listOf(-7, -2, -1, 0, 1, 2, 7)
            for (a in grid) for (b in grid) {
                val x = int.of(a); val y = int.of(b)
                assertEquals(a + b, m.int(x + y)); assertEquals(a + b, m.int(x + b)); assertEquals(a + b, m.int(a + y))
                assertEquals(a - b, m.int(x - y)); assertEquals(a - b, m.int(x - b)); assertEquals(a - b, m.int(a - y))
                assertEquals(a * b, m.int(x * y)); assertEquals(a * b, m.int(x * b)); assertEquals(a * b, m.int(a * y))
                assertEquals(-a, m.int(-x))
                assertEquals(a == b, m[x eq y]); assertEquals(a == b, m[x eq b])
                assertEquals(a != b, m[x neq y]); assertEquals(a != b, m[x neq b])
                assertEquals(a < b, m[x lt y]); assertEquals(a < b, m[x lt b])
                assertEquals(a <= b, m[x le y]); assertEquals(a <= b, m[x le b])
                assertEquals(a > b, m[x gt y]); assertEquals(a > b, m[x gt b])
                assertEquals(a >= b, m[x ge y]); assertEquals(a >= b, m[x ge b])
                assertEquals(a in -1..b, m[x inRange -1..b])
                val rx = real.of(a); val ry = real.of(b)
                assertEquals(Rational((a + b).toLong()), m[rx + ry]); assertEquals(Rational((a - b).toLong()), m[rx - b])
                assertEquals(Rational((a * b).toLong()), m[a * ry]); assertEquals(Rational(-a.toLong()), m[-rx])
                assertEquals(a < b, m[rx lt ry]); assertEquals(a >= b, m[rx ge b]); assertEquals(a == b, m[rx eq ry])
                if (b != 0) {
                    val r = Math.floorMod(a, Math.abs(b))                     // Euclidean remainder: 0 <= r < |b|
                    assertEquals(r, m.int(x.emod(y))); assertEquals((a - r) / b, m.int(x.ediv(y)))
                    assertEquals(r, m.int(x.emod(b))); assertEquals((a - r) / b, m.int(x.ediv(b)))
                    assertEquals(a / b, m.int(x.tdiv(y))); assertEquals(a % b, m.int(x.trem(y)))
                    assertEquals(a / b, m.int(x.tdiv(b))); assertEquals(a % b, m.int(x.trem(b)))
                    val q = Rational(a.toLong(), b.toLong())
                    assertEquals(q, m[rx / ry]); assertEquals(q, m[rx / b]); assertEquals(q, m[a / ry])
                }
            }
        }
    }
}
