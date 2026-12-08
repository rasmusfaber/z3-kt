// EXPECT-ERROR: actual type is 'Boolean', but 'BoolTerm' was expected
// A soft constraint is a constraint too: a Kotlin Boolean is not accepted.
import xyz.faber.z3.*

fun case(o: Z3Optimizer, x: IntTerm, y: IntTerm) {
    o.soft(x == y)
}
