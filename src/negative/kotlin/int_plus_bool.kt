// EXPECT-ERROR: actual type is 'BoolTerm', but 'IntTerm' was expected
// Bool and Int never mix implicitly; write x + b.toInt().
import xyz.faber.z3.*

fun case(x: IntTerm, b: BoolTerm) = x + b
