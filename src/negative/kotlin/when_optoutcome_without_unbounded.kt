// EXPECT-ERROR: Add the 'is Unbounded' branch
// A when over OptOutcome must handle Unbounded.
import xyz.faber.z3.*

fun case(o: OptOutcome) = when (o) {
    is Sat -> 1
    is Unsat -> 2
    is Unknown -> 3
    is NotAttained -> 4
}
