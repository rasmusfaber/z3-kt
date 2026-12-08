// EXPECT-ERROR: A Double or Float is not an exact number
// A Float dividend of a Real term, on the left.
import xyz.faber.z3.*

fun case(r: RealTerm) = 1.0f / r
