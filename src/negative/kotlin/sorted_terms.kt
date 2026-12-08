// EXPECT-ERROR: Iterable<T>.sorted(): List<T>' is inapplicable
// Terms are not Comparable, so a list of them cannot be sorted.
import xyz.faber.z3.*

fun case(xs: List<IntTerm>) = xs.sorted()
