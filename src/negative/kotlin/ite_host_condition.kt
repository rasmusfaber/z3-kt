// EXPECT-ERROR: actual type is 'Boolean', but 'BoolTerm' was expected
// The condition of ite is a term; write ite(x eq y, ..).
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm) = ite(x == y, x, y)
