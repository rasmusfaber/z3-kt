// EXPECT-ERROR: Int terms have no / or %
// % on an Int term with a number on the right is poisoned.
import xyz.faber.z3.*

fun case(x: IntTerm) = x % 2
