package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VecTest {
    @Test fun `the operators work coordinate by coordinate`() {
        z3 {
            val m = emptyModel()
            val a = int.vecOf(1, -2, 3); val b = int.vecOf(10, 20, 30); val four = int.of(4)
            assertEquals(listOf(11, 18, 33), m.ints((a + b).terms))
            assertEquals(listOf(-9, -22, -27), m.ints((a - b).terms))
            assertEquals(listOf(-1, 2, -3), m.ints((-a).terms))
            for (scaled in listOf(a * 4, 4 * a, a * four, four * a)) assertEquals(listOf(4, -8, 12), m.ints(scaled.terms))
        }
    }

    @Test fun `eq holds when every coordinate is equal, neq when one differs`() {
        z3 {
            val m = emptyModel()
            val a = int.vecOf(1, 2, 3)
            for (b in listOf(int.vecOf(1, 2, 3), int.vecOf(1, 2, 0))) {
                val same = m[b] == m[a]
                assertEquals(same, m[a eq b]); assertEquals(!same, m[a neq b])
            }
        }
    }

    @Test fun `lengths that differ are refused on the line, with both lengths in the message`() {
        z3 {
            val a = int.vec("a", 2); val b = int.vec("b", 3)
            assertContains(assertFailsWith<IllegalArgumentException> { a + b }.message.orEmpty(), "2 and 3 coordinates")
            assertFailsWith<IllegalArgumentException> { a eq b }
        }
    }
}
