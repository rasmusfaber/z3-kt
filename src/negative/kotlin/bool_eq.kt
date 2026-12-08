// EXPECT-ERROR: eq on booleans mis-parses in chains
// eq on booleans is poisoned; write a.iff(b).
import xyz.faber.z3.*

fun case(a: BoolTerm, b: BoolTerm) = a eq b
