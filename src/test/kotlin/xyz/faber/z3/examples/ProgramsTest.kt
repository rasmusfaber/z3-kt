package xyz.faber.z3.examples

import xyz.faber.z3.Rational
import xyz.faber.z3.rotaNeed
import xyz.faber.z3.rotaPatterns
import xyz.faber.z3.staffings
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** The four programs of Programs.kt. An expected value follows from the data as a comment says, or a plain search finds it. */
class ProgramsTest {
    @Test fun `a moving point that meets three others`() {
        // Built backwards from the solution: the point meets target i at time t, so a target with velocity w starts at
        // start + t * (velocity - w).
        val expected = Moving(start = Vec(5, -2, 9), velocity = Vec(2, -5, 4))
        val meetings = listOf(2L to Vec(1, -2, 0), 4L to Vec(-2, 3, 1), 7L to Vec(4, 0, -3))   // the time and the target's velocity
        val targets = meetings.map { (t, w) ->
            val (p, v) = expected
            Moving(Vec(p.x + t * (v.x - w.x), p.y + t * (v.y - w.y), p.z + t * (v.z - w.z)), w)
        }
        assertEquals(expected, interceptor(targets))
    }

    @Test fun `the fewest hires for a rota, a day no pattern covers, and a rota that cannot be staffed`() {
        // The rota (rotaPatterns and rotaNeed) and staffings, which lists every way to staff a rota by trying them all,
        // are in TestSupport.kt, because other tests use them too.
        assertEquals(staffings(rotaPatterns, rotaNeed).minOf { it.sum() }, fewestHires(rotaPatterns, rotaNeed))
        // One pattern covers the first two days, which need three people each: three hires. No pattern covers the last
        // day, so its sum is empty, which is 0: the rota can be staffed when that day needs nobody, and only then.
        assertEquals(3, fewestHires(listOf(listOf(0, 1)), listOf(3, 3, 0)))
        val impossible = assertFailsWith<IllegalStateException> { fewestHires(listOf(listOf(0, 1)), listOf(3, 3, 1)) }
        assertContains(impossible.message.orEmpty(), "No rota")
    }

    /**
     * A machine that mixes six digits with every operator. Much of what it computes on the way is negative, so that it
     * matters which way a division rounds and which sign a remainder has, the multiplication by 2^62 wraps, and many
     * inputs share an output.
     */
    private val mixer = listOf(
        "a = in * in", "b = in - 7", "b = a * b", "b = b / 4",
        "c = in ^ b", "c = c & 13",
        "d = in - 5", "d = d * 4611686018427387904", "d = d < 0",
        "e = in - 6", "e = e % 4",
        "out = b * 100", "out = out + c", "out = out * 10", "out = out + e", "out = out - d",
    )

    /** The machine of `smallestInput` on Kotlin's own Long: what [program] leaves in [output] for [input], or null when it divides by 0. */
    private fun run(program: List<String>, output: String, input: String): Long? {
        val registers = mutableMapOf<String, Long>()
        val unread = input.iterator()
        fun operand(word: String) = if (word == "in") unread.next().digitToInt().toLong() else word.toLongOrNull() ?: registers[word] ?: 0
        for (instruction in program) {
            val (register, _, left, operator, right) = instruction.split(' ')
            val x = operand(left); val y = operand(right)
            registers[register] = when (operator) {
                "+" -> x + y
                "-" -> x - y
                "*" -> x * y
                "/" -> if (y == 0L) return null else x / y
                "%" -> if (y == 0L) return null else x % y
                "&" -> x and y
                "^" -> x xor y
                "<" -> if (x < y) 1 else 0
                else -> error("unknown operator $operator")
            }
        }
        return registers[output] ?: 0
    }

    @Test fun `the smallest input for an output is the smallest that a plain interpreter finds`() {
        val target = run(mixer, "out", "764309") ?: error("the mixer never divides by 0")
        val smallest = (0L..764_309).first { run(mixer, "out", it.toString().padStart(6, '0')) == target }   // counting up from 0
        assertTrue(target < 0 && smallest < 764_309, "the output is negative, and a smaller input than the one it came from gives it too")
        assertEquals(smallest, smallestInput(mixer, "out", target))
        // Four more digits are read and never used, so the smallest input ends in four zeros. That number no longer fits in 32 bits.
        assertTrue(smallest * 10_000 > Int.MAX_VALUE)
        assertEquals(smallest * 10_000, smallestInput(mixer + List(4) { "spare = in + 0" }, "out", target))
        assertEquals(1, smallestInput(listOf("out = 0 / in"), "out", 0))        // the input 0 divides by 0, so it has no output
        assertEquals(null, smallestInput(listOf("out = in * 0"), "out", 1))     // out ends at 0 whatever the digit
    }

    @Test fun `the position of a point when the relations allow one only`() {
        // S divides the segment from A to C in the ratio 1 : 2, so C = 3 * S - 2 * A = (7, 5), and ABCD is a parallelogram,
        // so D = A + C - B = (2, 8).
        val relations = listOf(Divides("S", "A", "C", 1, 2), Fixed("A", 1, 2), Fixed("S", 3, 3), Fixed("B", 6, -1), Parallelogram("A", "B", "C", "D"))
        assertEquals(Position(Rational(2), Rational(8)), positionOf(relations, "D"))
        assertEquals(Position(Rational(3), Rational(23, 4)), positionOf(relations + Divides("T", "B", "D", 3, 1), "T"))   // three quarters of the way from B to D
        val withoutB = relations - Fixed("B", 6, -1)                             // now D can be anywhere, and C is where it was
        assertEquals(null, positionOf(withoutB, "D"))
        assertEquals(Position(Rational(7), Rational(5)), positionOf(withoutB, "C"))
    }
}
