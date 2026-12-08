// EXPECT-ERROR: A Double or Float is not an exact number
// A Double literal as a branch of ite.
import xyz.faber.z3.*

fun case(c: BoolTerm, r: RealTerm) = ite(c, r, 0.5)
