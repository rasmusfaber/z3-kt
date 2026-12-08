// EXPECT-ERROR: actual type is 'RealTerm', but 'IntTerm' was expected
// Int and Real never mix implicitly; write x.toReal() + r.
import xyz.faber.z3.*

fun case(x: IntTerm, r: RealTerm) = x + r
