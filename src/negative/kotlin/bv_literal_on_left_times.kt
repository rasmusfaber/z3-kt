// EXPECT-ERROR: actual type is 'BvTerm<Long>', but 'Int' was expected
// There are no left-hand literals for bit-vectors; write l * 3.
import xyz.faber.z3.*

fun case(l: BvTerm<Long>) = 3 * l
