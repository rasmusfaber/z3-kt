// EXPECT-ERROR: actual type is 'Int', but 'Byte' was expected
// A literal operand of a standard sort has type V: 200 is not a Byte.
import xyz.faber.z3.*

fun case(b: BvTerm<Byte>) = b le 200
