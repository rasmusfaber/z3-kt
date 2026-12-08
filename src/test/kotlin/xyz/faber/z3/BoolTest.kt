package xyz.faber.z3

import kotlin.test.Test
import kotlin.test.assertEquals

class BoolTest {
    @Test fun `connectives agree with Kotlin on every assignment`() {
        z3 {
            val m = emptyModel()
            for (a in listOf(false, true)) for (b in listOf(false, true)) {
                val p = bool.of(a); val q = bool.of(b)
                assertEquals(a && b, m[p and q]); assertEquals(!a || b, m[p.implies(q)])
                assertEquals(a == b, m[p.iff(q)]); assertEquals(a != b, m[p.xor(q)]); assertEquals(!a, m[!p])
                assertEquals(listOf(a, b), m[listOf(p, q)])
            }
            assertEquals(false, m[bool("unconstrained")])           // completion: the sort's default
        }
    }
}
