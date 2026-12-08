// EXPECT-ERROR: Unresolved reference 'and'
// A continuation line starting with `and` is a separate statement; there is no and(...) function to call.
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm): BoolTerm {
    val both = (x gt 0)
        and (y gt 0)
    return both
}
