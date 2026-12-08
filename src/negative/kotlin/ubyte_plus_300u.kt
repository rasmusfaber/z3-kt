// EXPECT-ERROR: actual type is 'UInt', but 'UByte' was expected
// 300u is not a UByte.
import xyz.faber.z3.*

fun case(u: BvTerm<UByte>) = u + 300u
