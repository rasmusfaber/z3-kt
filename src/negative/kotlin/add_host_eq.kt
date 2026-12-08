// EXPECT-ERROR: Write a eq b, a neq b, a lt b, x inRange 1..9, allOf(a, b).
// == is decided by Kotlin at once; add(Boolean) is poisoned.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm, y: IntTerm) {
    s.add(x == y)
}
