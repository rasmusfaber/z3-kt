// EXPECT-OK
// equal is generic, so sort, width and signedness are checked when the line runs.
import xyz.faber.z3.*

fun case(x: IntTerm, c: BoolTerm, l: BvTerm<Long>, b: BvTerm<Byte>) = listOf(equal(x, c), equal(l, b))
