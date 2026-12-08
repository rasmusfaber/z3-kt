// EXPECT-ERROR: actual type is 'RealTerm', but 'IntTerm' was expected
// Int and Real do not compare.
import xyz.faber.z3.*

fun case(x: IntTerm, r: RealTerm) = x eq r
