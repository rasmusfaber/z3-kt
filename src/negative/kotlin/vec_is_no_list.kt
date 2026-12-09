// EXPECT-ERROR: is inapplicable because of a receiver type mismatch. Actual receiver type is 'TermVec<IntTerm, BigInteger>'
// A vector is not a list, so it has no list functions; the list is v.terms.
import xyz.faber.z3.*

fun Z3.case(v: IntVec) = v.sum()
