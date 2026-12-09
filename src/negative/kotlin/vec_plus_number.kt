// EXPECT-ERROR: actual type is 'Int', but 'TermVec<IntTerm, BigInteger>' was expected
// A number is not added to every coordinate; a constant becomes a vector with int.vecOf(1, 1).
import xyz.faber.z3.*

fun case(v: IntVec) = v + 1
