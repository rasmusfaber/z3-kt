// EXPECT-ERROR: Write a eq b, a neq b, a lt b, x inRange 1..9, allOf(a, b).
// `in` over a list of terms is a structural membership test, a Kotlin Boolean.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm, y: IntTerm) {
    s.add(x in listOf(x, y))
}
