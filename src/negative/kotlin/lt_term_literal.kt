// EXPECT-ERROR: they cannot build a constraint
// < against a number is poisoned the same way.
import xyz.faber.z3.*

fun case(x: IntTerm) = x < 5
