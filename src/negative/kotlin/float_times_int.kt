// EXPECT-ERROR: A Double or Float is not an exact number
// A Float operand on an Int term, on the left.
import xyz.faber.z3.*

fun case(x: IntTerm) = 2.0f * x
