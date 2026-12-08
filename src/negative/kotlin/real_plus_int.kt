// EXPECT-ERROR: actual type is 'IntTerm', but 'RealTerm' was expected
// Real and Int never mix implicitly.
import xyz.faber.z3.*

fun case(x: IntTerm, r: RealTerm) = r + x
