package xyz.faber.z3

import org.junit.jupiter.api.Tag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTimedValue

@Tag("slow")
class UniqueSlowTest {
    /**
     * The moving points of UniqueTest with large coordinates, again built backwards from the solution. Z3 finds the
     * point in under a second, and proving that no other point meets the three is far harder: in the runs so far the
     * second check gave up, so the outcome was Undecided, and it gave up about a minute after its timeout of 30 seconds.
     * The test records what happens, it does not bound it.
     */
    @Test fun `with large coordinates the meeting point is unique or undecided, and right either way`() {
        val start = listOf(551_357_519_194, 916_562_777_525, 501_198_154_800); val velocity = listOf(-7_571L, 5_111, 1_488)
        val times = listOf(43_260_127L, 91_417_629, 67_303_716)
        val targetVelocities = listOf(listOf(3_657L, 1_028, -9_700), listOf(9_963L, 8_323, 1_116), listOf(-7_955L, 5_483, 2_272))
        z3 {
            val s = solver(); val x by int; val y by int; val z by int; val vx by int; val vy by int; val vz by int
            for ((i, w) in targetVelocities.withIndex()) {
                val from = List(3) { start[it] + times[i] * (velocity[it] - w[it]) }   // where the target starts
                val t = int("t$i")
                s.add(t ge 0, x + t * vx eq from[0] + t * w[0], y + t * vy eq from[1] + t * w[1], z + t * vz eq from[2] + t * w[2])
            }
            val (outcome, elapsed) = measureTimedValue { s.solveUnique(x, y, z, timeout = 30.seconds) }
            println("moving points with large coordinates: $outcome after $elapsed")
            val model = when (outcome) {
                is Unique -> outcome.model
                is Undecided -> outcome.model
                else -> fail("expected Unique or Undecided, but got $outcome")
            }
            assertEquals(start, model.longs(listOf(x, y, z)))
        }
    }
}
