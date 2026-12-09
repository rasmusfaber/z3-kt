// EXPECT-ERROR: actual type is 'TermVec<RealTerm, Rational>', but 'TermVec<IntTerm, BigInteger>' was expected
// An Int vector and a Real vector never mix, as an Int term and a Real term do not.
import xyz.faber.z3.*

fun case(v: IntVec, r: RealVec) = v + r
