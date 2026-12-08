// EXPECT-WARNING: Unused return value of 'ge'
// A constraint built in a lambda and not added.
import xyz.faber.z3.*

fun case(xs: List<IntTerm>) {
    xs.forEach { it ge 0 }
}
