// EXPECT-ERROR: A Double or Float is not an exact number, so it cannot scale a vector
// A Float scalar on a vector, on the left.
import xyz.faber.z3.*

fun case(v: IntVec) = 2.0f * v
