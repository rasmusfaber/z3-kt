// EXPECT-ERROR: Add the 'is Unknown' branch
// The same holds for a when used as a statement.
import xyz.faber.z3.*

fun case(o: Outcome) {
    when (o) {
        is Sat -> println(1)
        is Unsat -> println(2)
    }
}
