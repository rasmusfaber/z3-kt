// EXPECT-ERROR: Overload resolution ambiguity
// No library function is named sumOf: the stdlib one has no overload for terms. Write list.sum() inside the Z3.
import xyz.faber.z3.*

fun case(xs: List<IntTerm>) = xs.sumOf { it }
