// EXPECT-ERROR: A Double or Float is not an exact number, so it cannot scale a vector
// A Double scalar on a vector, on the left.
import xyz.faber.z3.*

fun case(r: RealVec) = 0.5 * r
