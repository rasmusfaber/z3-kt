// EXPECT-OK
// == between two terms compiles and is structural, so this if is silently wrong. Write ite(x eq y, ..).
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm, y: IntTerm) {
    if (x == y) s.add(x gt 100)
}
