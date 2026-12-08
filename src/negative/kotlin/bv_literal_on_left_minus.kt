// EXPECT-ERROR: actual type is 'BvTerm<Long>', but 'Int' was expected
// There are no left-hand literals for bit-vectors; write int64.of(3) - l.
import xyz.faber.z3.*

fun case(l: BvTerm<Long>) = 3 - l
