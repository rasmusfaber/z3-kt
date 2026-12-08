// EXPECT-ERROR: Add the 'is Undecided' branch
// A when over UniqueOutcome must handle Undecided.
import xyz.faber.z3.*

fun case(o: UniqueOutcome) = when (o) {
    is Unique -> 1
    is Ambiguous -> 2
    is Unsat -> 3
    is Unknown -> 4
}
