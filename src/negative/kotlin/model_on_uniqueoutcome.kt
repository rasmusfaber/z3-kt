// EXPECT-ERROR: Unresolved reference 'model'
// A UniqueOutcome has no model until its kind is known.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm) = s.solveUnique(x).model
