// EXPECT-ERROR: T.coerceAtLeast(minimumValue: T): T' is inapplicable
// Terms are not Comparable, so coerceAtLeast does not accept them.
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm) = x.coerceAtLeast(y)
