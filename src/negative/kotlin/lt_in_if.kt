// EXPECT-ERROR: they cannot build a constraint
// < in a host position (an if condition) is poisoned too; write ite(x lt y, x, y).
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm) = if (x < y) x else y
