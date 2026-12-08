// EXPECT-ERROR: A Double or Float is not an exact number
// A Double operand on a Real term, on the right.
import xyz.faber.z3.*

fun case(r: RealTerm) = r lt 0.5
