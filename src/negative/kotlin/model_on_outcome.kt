// EXPECT-ERROR: Unresolved reference 'model'
// An Outcome has no model until it is known to be Sat.
import xyz.faber.z3.*

fun case(s: Z3Solver) = s.solve().model
