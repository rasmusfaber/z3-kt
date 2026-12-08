// EXPECT-OK
// ite is generic, so sort, width and signedness are checked when the line runs.
import xyz.faber.z3.*

fun case(c: BoolTerm, x: IntTerm, r: RealTerm, l: BvTerm<Long>, b: BvTerm<Byte>, u: BvTerm<ULong>): List<Term<*>> =
    listOf(ite(c, x, r), ite(c, l, b), ite(c, l, u))
