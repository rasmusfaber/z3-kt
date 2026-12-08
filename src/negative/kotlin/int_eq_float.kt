// EXPECT-ERROR: A Double or Float is not an exact number
// A Float operand on an Int term, on the right.
import xyz.faber.z3.*

fun case(x: IntTerm) = x eq 1.5f
