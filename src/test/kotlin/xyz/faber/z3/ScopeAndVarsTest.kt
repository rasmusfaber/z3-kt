package xyz.faber.z3

import com.microsoft.z3.Z3Exception
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class ScopeAndVarsTest {
    @Test fun `block returns its value, allows early return and closes the context`() {
        assertEquals(42, z3 { 42 })
        fun early(flag: Boolean): Int = z3 { if (flag) return 1; 2 }
        assertEquals(1, early(true)); assertEquals(2, early(false))
        val leaked = z3 { bool("p") }
        val e = assertFailsWith<Z3Exception> { leaked.toString() }
        assertContains(e.message.orEmpty(), "Context closed")
    }

    @Test fun `variables are named by property, by string, as lists and as grids`() {
        z3 {
            val p by bool
            assertEquals("p", p.toString())
            assertEquals("q", bool("q").toString())
            assertEquals(listOf("b_0", "b_1", "b_2"), bool.list("b", 3).map { it.toString() })
            assertEquals("c_1_0", bool.grid("c", 2, 2)[1][0].toString())
            assertEquals(emptyList(), bool.list("e", 0))
            assertEquals("|x y|", bool("x y").toString())          // a name with a space is kept verbatim
        }
    }

    @Test fun `a name is declared once, and fresh never collides`() {
        z3 {
            val p by bool
            val e = assertFailsWith<IllegalArgumentException> { bool(p.toString()) }
            assertContains(e.message.orEmpty(), "fresh()")
            val inLoop = assertFailsWith<IllegalArgumentException> { repeat(2) { val t by bool; assertEquals("t", t.toString()) } }
            assertContains(inLoop.message.orEmpty(), "fresh()")
            val a = bool.fresh("t"); val b = bool.fresh("t")
            assertNotEquals(a, b)
            assertFailsWith<IllegalArgumentException> { bool(a.toString()) }   // the generated name is registered too
            val quoted = bool.fresh("x y")                                     // prints as |x y!0|; its name is x y!0
            assertFailsWith<IllegalArgumentException> { bool(quoted.raw.funcDecl.name.toString()) }
        }
    }

    @Test fun `the message for a name declared twice says what to do when the same variable is meant`() {
        z3 {
            val x by int
            val e = assertFailsWith<IllegalArgumentException> { int("x") }
            assertContains(e.message.orEmpty(), "\"x\" is already declared")
            assertContains(e.message.orEmpty(), "keep")
            assertContains(e.message.orEmpty(), "Variables by name")
            assertEquals("x", x.toString())
        }
    }

    @Test fun `fresh asks Z3 for another name when the generated one is already declared`() {
        z3 {
            val byHand = List(3) { bool("t!$it") }                             // the names Z3 generates first for the prefix t
            val fresh = bool.fresh("t")
            assertEquals("t!3", fresh.toString())
            assertFalse(fresh in byHand)
        }
    }

    @Test fun `terms are equal when they are the same expression, and wrap checks the sort`() {
        z3 {
            val p by bool; val q by bool
            assertEquals(p and q, p and q)
            assertNotEquals(p and q, q and p)
            assertEquals(1, mapOf((p and q) to 1)[p and q])
            assertEquals("r", bool.wrap(ctx.mkBoolConst("r")).toString())
            assertFailsWith<IllegalArgumentException> { bool.wrap(ctx.mkInt(1)) }
        }
    }

    @Test fun `terms work as keys of a hash table`() {
        z3 {
            val p by bool; val q by bool
            assertEquals(1, hashMapOf((p and q) to 1)[p and q])               // mapOf with one pair compares with equals and never hashes
        }
    }

    @Test fun `a grid has rows of columns`() {
        z3 {
            val names = bool.grid("g", 2, 3).map { row -> row.map { it.toString() } }
            assertEquals(listOf(listOf("g_0_0", "g_0_1", "g_0_2"), listOf("g_1_0", "g_1_1", "g_1_2")), names)
        }
    }

    @Test fun `a term's own wrap checks the sort and the width`() {
        z3 {
            val p by bool; val x by int; val h by int16
            assertEquals(p, p.wrap(p.raw))
            assertFailsWith<IllegalArgumentException> { p.wrap(ctx.mkInt(1)) }
            assertFailsWith<IllegalArgumentException> { x.wrap(ctx.mkReal(1)) }
            assertFailsWith<IllegalArgumentException> { h.wrap(ctx.mkBV(1, 32)) }
        }
    }
}
