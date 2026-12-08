// EXPECT-ERROR: A Double or Float is not an exact number
// A Float literal as the first branch of ite.
import xyz.faber.z3.*

fun case(c: BoolTerm, x: IntTerm) = ite(c, 0.5f, x)
