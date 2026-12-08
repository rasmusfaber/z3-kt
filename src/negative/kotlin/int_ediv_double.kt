// EXPECT-ERROR: A Double or Float is not an exact number
// A Double operand of an Int division method.
import xyz.faber.z3.*

fun case(x: IntTerm) = x.ediv(2.0)
