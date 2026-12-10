package xyz.faber.z3

import com.microsoft.z3.Z3Exception
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ScopeAndVarsTest {
    @Test fun `the block closes its context`() {
        val leaked = z3 { bool("p") }
        assertContains(assertFailsWith<Z3Exception> { leaked.toString() }.message.orEmpty(), "Context closed")
    }

    @Test fun `a name is declared once, for a variable and for a function`() {
        z3 {
            // Unchecked, the second t is the first one again: every pass of the loop would share one variable.
            assertFailsWith<IllegalArgumentException> { repeat(2) { val t by bool; assertEquals("t", t.toString()) } }
            val f by function(int, int)
            assertFailsWith<IllegalArgumentException> { function(int, int)(f.raw.name.toString()) }
        }
    }

    @Test fun `wrap rejects a raw expression of another sort and of another Z3`() {
        z3 {
            assertFailsWith<IllegalArgumentException> { int.wrap(ctx.mkReal(1)) }
            Z3().use { other -> assertFailsWith<IllegalArgumentException> { int.wrap(other.ctx.mkInt(1)) } }   // sort Int on both sides
        }
    }

    @Test fun `a grid has rows of columns`() {
        z3 {
            val names = bool.grid("g", 2, 3).map { row -> row.map { it.toString() } }
            assertEquals(listOf(listOf("g_0_0", "g_0_1", "g_0_2"), listOf("g_1_0", "g_1_1", "g_1_2")), names)
        }
    }
}
