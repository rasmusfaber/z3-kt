// EXPECT-ERROR: actual type is 'Int', but 'UByte' was expected
// An unsigned sort takes unsigned literals: write u + 3u.
import xyz.faber.z3.*

fun case(u: BvTerm<UByte>) = u + 3
