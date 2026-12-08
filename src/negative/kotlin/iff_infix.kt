// EXPECT-ERROR: iff is a method, not infix
// iff is a method; the infix form is a poisoned extension.
import xyz.faber.z3.*

fun case(a: BoolTerm, b: BoolTerm) = a iff b
