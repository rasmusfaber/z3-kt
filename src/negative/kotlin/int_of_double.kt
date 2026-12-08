// EXPECT-ERROR: A Double or Float is not an exact number
// A Double literal for an Int term.
import xyz.faber.z3.*

fun Z3.case() = int.of(1.0)
