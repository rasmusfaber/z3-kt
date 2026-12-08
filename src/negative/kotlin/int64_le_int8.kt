// EXPECT-ERROR: actual type is 'BvTerm<Byte>', but 'BvTerm<Long>' was expected
// Mixing widths in a comparison is a compile error for the standard sorts.
import xyz.faber.z3.*

fun case(l: BvTerm<Long>, b: BvTerm<Byte>) = l le b
