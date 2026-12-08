// EXPECT-ERROR: Add the 'is Unknown' branch
// A when over Outcome needs no else, so forgetting Unknown is an error.
import xyz.faber.z3.*

fun case(o: Outcome) = when (o) {
    is Sat -> 1
    is Unsat -> 2
}
