// EXPECT-ERROR: `and` is the only infix connective
// `and` is the only infix connective; infix `or` is poisoned.
import xyz.faber.z3.*

fun case(a: BoolTerm, b: BoolTerm, c: BoolTerm) = a or b and c
