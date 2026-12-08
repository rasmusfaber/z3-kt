// EXPECT-ERROR: they cannot build a constraint
// The poisoned compareTo sits on Term, so bit-vectors have it as well.
import xyz.faber.z3.*

fun case(a: BvTerm<Long>, b: BvTerm<Long>) = a >= b
