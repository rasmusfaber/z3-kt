// EXPECT-ERROR: Int terms have no / or %
// / on Int terms is poisoned: Euclidean or truncating?
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm) = x / y
