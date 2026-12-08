// EXPECT-ERROR: A Double or Float is not an exact number
// A Double divisor of a Real term; write r / 2.
import xyz.faber.z3.*

fun case(r: RealTerm) = r / 2.0
