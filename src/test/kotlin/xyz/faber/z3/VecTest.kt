package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class VecTest {
    // The README's vector snippet in TheoriesTest reads +, - and * by a number on the right, with values.
    @Test fun `unary minus and the other ways to scale work coordinate by coordinate`() {
        z3 {
            val m = emptyModel()
            val a = int.vecOf(1, -2, 3); val four = int.of(4)
            assertEquals(listOf(-1, 2, -3), m.ints((-a).terms))
            for (scaled in listOf(4 * a, a * four, four * a)) assertEquals(listOf(4, -8, 12), m.ints(scaled.terms))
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

    @Test fun `vectors of different lengths are refused on the line`() {
        z3 {
            val a = int.vec("a", 2); val b = int.vec("b", 3)
            assertFailsWith<IllegalArgumentException> { a eq b }                 // Kotlin's zip would compare the first two coordinates only
        }
    }
}
