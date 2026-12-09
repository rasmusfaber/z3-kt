// EXPECT-ERROR: BvTerm<BigInteger>
// A vector has no division. The message names BvTerm<BigInteger>, the type whose extension is called div, as the README says.
import xyz.faber.z3.*

fun case(v: RealVec) = v / 2
