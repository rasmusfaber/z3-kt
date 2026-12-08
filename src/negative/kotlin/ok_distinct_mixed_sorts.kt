// EXPECT-OK
// distinct is generic, so sorts are checked when the line runs.
import xyz.faber.z3.*

fun case(x: IntTerm, r: RealTerm, b: BoolTerm) = distinct(x, r, b)
