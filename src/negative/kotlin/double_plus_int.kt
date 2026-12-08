// EXPECT-ERROR: A Double or Float is not an exact number
// A Double operand on an Int term, on the left.
import xyz.faber.z3.*

fun case(x: IntTerm) = 1.5 + x
