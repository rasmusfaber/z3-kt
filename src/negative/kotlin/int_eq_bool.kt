// EXPECT-ERROR: actual type is 'BoolTerm', but 'IntTerm' was expected
// Int and Bool do not compare; write x eq b.toInt().
import xyz.faber.z3.*

fun case(x: IntTerm, b: BoolTerm) = x eq b
