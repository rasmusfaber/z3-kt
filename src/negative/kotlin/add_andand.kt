// EXPECT-ERROR: Write a eq b, a neq b, a lt b, x inRange 1..9, allOf(a, b).
// && needs Kotlin Booleans; write a and b, or allOf(a, b).
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm, y: IntTerm) {
    s.add((x gt 0) && (y gt 0))
}
