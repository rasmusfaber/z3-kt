// EXPECT-ERROR: actual type is 'BoolTerm', but 'IntTerm' was expected
// minimize has overloads for Int, Real and bit-vector terms only.
import xyz.faber.z3.*

fun case(o: Z3Optimizer, b: BoolTerm) {
    o.minimize(b)
}
