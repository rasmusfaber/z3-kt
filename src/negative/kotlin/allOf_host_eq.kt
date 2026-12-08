// EXPECT-ERROR: actual type is 'Boolean', but 'BoolTerm' was expected
// allOf combines terms; a Kotlin Boolean is not accepted.
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm) = allOf(x gt 0, x == y)
