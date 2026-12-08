// EXPECT-ERROR: actual type is 'Boolean', but 'BoolTerm' was expected
// An assumption is a constraint too: a Kotlin Boolean is not accepted.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm, y: IntTerm) = s.solve(x == y)
