// EXPECT-ERROR: A Double or Float is not an exact number
// A range of Doubles is a Double operand.
import xyz.faber.z3.*

fun case(x: RealTerm) = x inRange 0.5..1.5
