// EXPECT-ERROR: Write a eq b, a neq b, a lt b, x inRange 1..9, allOf(a, b).
// `in` returns a Kotlin Boolean; write x inRange 1..9.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm) {
    s.add(x in 1..9)
}
