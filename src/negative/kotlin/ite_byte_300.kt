// EXPECT-ERROR: actual type is 'Int', but 'Byte' was expected
// A literal branch of ite has type V as well.
import xyz.faber.z3.*

fun case(c: BoolTerm, b: BvTerm<Byte>) = ite(c, b, 300)
