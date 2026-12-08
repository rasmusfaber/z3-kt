// EXPECT-ERROR: eq on booleans mis-parses in chains
// `a eq b and c eq d` would parse as ((a eq b) and c) eq d.
import xyz.faber.z3.*

fun case(a: BoolTerm, b: BoolTerm, c: BoolTerm, d: BoolTerm) = a eq b and c eq d
