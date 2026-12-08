// EXPECT-ERROR: actual type is 'BvTerm<ULong>', but 'BvTerm<Long>' was expected
// Mixing signedness in an operator is a compile error for the standard sorts.
import xyz.faber.z3.*

fun case(l: BvTerm<Long>, u: BvTerm<ULong>) = l + u
