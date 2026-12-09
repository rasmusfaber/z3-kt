// EXPECT-ERROR: A Double or Float is not an exact number, so it cannot scale a vector
// A Double scalar on a vector, on the right.
import xyz.faber.z3.*

fun case(r: RealVec) = r * 0.5
