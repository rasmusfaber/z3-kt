// EXPECT-ERROR: inferred type is 'BoolTerm' but 'Boolean' was expected
// A term is not a condition; write ite(c, a, b).
import xyz.faber.z3.*

fun case(c: BoolTerm) {
    if (c) println()
}
