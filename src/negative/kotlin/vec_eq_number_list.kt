// EXPECT-ERROR: actual type is 'List<Int>', but 'TermVec<IntTerm, BigInteger>' was expected
// A list of numbers is not a vector; write v eq int.vecOf(1, 2).
import xyz.faber.z3.*

fun case(v: IntVec) = v eq listOf(1, 2)
