// EXPECT-ERROR: A comparison binds no tighter than `and`
// `x gt 0 and y gt 0` parses as ((x gt 0) and y) gt 0: write (x gt 0) and (y gt 0), or allOf(x gt 0, y gt 0).
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm) = x gt 0 and y gt 0
