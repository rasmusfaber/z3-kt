// EXPECT-ERROR: xor is a method, not infix
// xor is a method; the infix form is a poisoned extension.
import xyz.faber.z3.*

fun case(a: BoolTerm, b: BoolTerm) = a xor b
