// EXPECT-ERROR: actual type is 'IntTerm', but 'TermVec<IntTerm, BigInteger>' was expected
// A single term is not added to every coordinate.
import xyz.faber.z3.*

fun case(v: IntVec, x: IntTerm) = v + x
