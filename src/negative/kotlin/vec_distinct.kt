// EXPECT-ERROR: actual type is 'TermVec<IntTerm, BigInteger>', but 'Term<*>' was expected
// distinct takes terms; the coordinates of a vector are v.terms.
import xyz.faber.z3.*

fun Z3.case(v: IntVec) = distinct(v)
