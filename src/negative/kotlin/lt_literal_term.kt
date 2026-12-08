// EXPECT-ERROR: actual type is 'IntTerm', but 'Int' was expected
// A number on the left of < has no compareTo for a term.
import xyz.faber.z3.*

fun case(x: IntTerm) = 5 < x
