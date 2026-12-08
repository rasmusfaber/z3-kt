// EXPECT-ERROR: they cannot build a constraint
// < cannot build a constraint; compareTo on terms is poisoned.
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm) = x < y
