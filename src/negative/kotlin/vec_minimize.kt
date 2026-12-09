// EXPECT-ERROR: actual type is 'TermVec<IntTerm, BigInteger>', but 'IntTerm' was expected
// An objective is one term, such as v.terms.sum().
import xyz.faber.z3.*

fun case(o: Z3Optimizer, v: IntVec) {
    o.minimize(v)
}
