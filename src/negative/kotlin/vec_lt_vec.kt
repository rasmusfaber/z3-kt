// EXPECT-ERROR: BvTerm<BigInteger>
// Vectors are not ordered. The message names BvTerm<BigInteger>, the type whose extension is called lt, as the README says.
import xyz.faber.z3.*

fun case(v: IntVec, w: IntVec) = v lt w
