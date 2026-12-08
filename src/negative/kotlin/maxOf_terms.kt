// EXPECT-ERROR: T : Comparable<T>> maxOf(a: T, b: T)
// Terms are not Comparable, so maxOf does not accept them. Write max(a, b).
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm) = maxOf(x, y)
