// EXPECT-ERROR: Unresolved reference 'model'
// An OptOutcome has no model until its kind is known.
import xyz.faber.z3.*

fun case(o: Z3Optimizer) = o.solve().model
