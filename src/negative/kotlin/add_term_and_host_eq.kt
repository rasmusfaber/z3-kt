// EXPECT-ERROR: actual type is 'Boolean', but 'BoolTerm' was expected
// A Boolean mixed with a term in one add is an overload-resolution error.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm, y: IntTerm) {
    s.add(x gt 0, x == y)
}
