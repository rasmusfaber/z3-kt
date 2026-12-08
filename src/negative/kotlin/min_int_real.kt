// EXPECT-ERROR: actual type is 'RealTerm', but 'IntTerm' was expected
// min and max are generic over one arithmetic term class, so Int and Real do not mix there either.
import xyz.faber.z3.*

fun case(x: IntTerm, r: RealTerm) = min(x, r)
