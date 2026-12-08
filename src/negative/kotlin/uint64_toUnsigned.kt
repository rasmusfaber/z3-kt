// EXPECT-ERROR: Actual receiver type is 'BvTerm<ULong>'
// toUnsigned exists on signed terms only.
import xyz.faber.z3.*

fun case(u: BvTerm<ULong>) = u.toUnsigned()
