// EXPECT-ERROR: No value passed for parameter 'limit'
// limit follows a vararg, so it must be named.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm) = s.solutions(x, 5)
