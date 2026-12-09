// EXPECT-ERROR: actual type is 'TermVec<RealTerm, Rational>', but 'TermVec<IntTerm, BigInteger>' was expected
// An Int vector and a Real vector do not compare.
import xyz.faber.z3.*

fun case(v: IntVec, r: RealVec) = v eq r
