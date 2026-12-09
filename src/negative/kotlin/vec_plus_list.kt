// EXPECT-ERROR: actual type is 'List<IntTerm>', but 'TermVec<IntTerm, BigInteger>' was expected
// A vector combines only with a vector; a list of terms becomes one with TermVec(list).
import xyz.faber.z3.*

fun case(v: IntVec, xs: List<IntTerm>) = v + xs
