// EXPECT-ERROR: implies is a method, not infix
// implies is a method; the infix form is a poisoned extension.
import xyz.faber.z3.*

fun case(a: BoolTerm, b: BoolTerm) = a implies b
