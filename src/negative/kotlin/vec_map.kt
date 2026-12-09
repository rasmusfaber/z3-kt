// EXPECT-ERROR: Unresolved reference 'map' on receiver of type 'TermVec<IntTerm, BigInteger>'
// A vector is not an Iterable; the list is v.terms.
import xyz.faber.z3.*

fun case(v: IntVec) = v.map { it }
