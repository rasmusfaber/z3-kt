// EXPECT-OK
// A constraint kept in a val and never added is not reported by the return-value checker.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm) {
    val positive = x gt 0
    s.add(x lt 9)
}
