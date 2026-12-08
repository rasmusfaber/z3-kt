// EXPECT-ERROR: actual type is 'RealTerm', but 'Symbolic<BigInteger>' was expected
// model.long reads integers only; a real is read with model[r] or model.double(r).
import xyz.faber.z3.*

fun case(m: Z3Model, r: RealTerm) = m.long(r)
