// EXPECT-ERROR: No value passed for parameter 'first'
// Enumeration is relative to listed terms: at least one is required.
import xyz.faber.z3.*

fun case(s: Z3Solver) = s.solutions(limit = 5)
