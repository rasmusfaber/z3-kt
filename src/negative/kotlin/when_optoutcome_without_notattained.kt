// EXPECT-ERROR: Add the 'is NotAttained' branch
// A when over OptOutcome must handle NotAttained.
import xyz.faber.z3.*

fun case(o: OptOutcome) = when (o) {
    is Sat -> 1
    is Unsat -> 2
    is Unknown -> 3
    is Unbounded -> 4
}
