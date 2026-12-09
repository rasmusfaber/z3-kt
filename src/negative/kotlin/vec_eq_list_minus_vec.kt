// EXPECT-ERROR: actual type is 'List<Symbolic<Any>>', but 'TermVec<IntTerm, BigInteger>' was expected
// On a list, minus is Kotlin's and removes an element. What it returns is a list, which a vector does not compare with.
import xyz.faber.z3.*

fun case(c: IntVec, xs: List<IntTerm>, b: IntVec) = c eq xs - b
