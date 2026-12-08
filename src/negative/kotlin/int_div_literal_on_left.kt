// EXPECT-ERROR: Int terms have no / or %
// / with a number on the left of an Int term is poisoned.
import xyz.faber.z3.*

fun case(x: IntTerm) = 10 / x
