// EXPECT-ERROR: actual type is 'IntTerm', but 'BoolTerm' was expected
// Bool and Int do not compare.
import xyz.faber.z3.*

fun case(x: IntTerm, b: BoolTerm) = b eq x
