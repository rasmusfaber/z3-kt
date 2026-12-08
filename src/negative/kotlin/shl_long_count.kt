// EXPECT-ERROR: actual type is 'Long', but 'Int' was expected
// A constant shift count is an Int for every sort.
import xyz.faber.z3.*

fun case(l: BvTerm<Long>) = l shl 3L
