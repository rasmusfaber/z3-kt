// EXPECT-ERROR: A Double or Float is not an exact number
// A Double operand on an Int term, on the right.
import xyz.faber.z3.*

fun case(x: IntTerm) = x + 1.5
