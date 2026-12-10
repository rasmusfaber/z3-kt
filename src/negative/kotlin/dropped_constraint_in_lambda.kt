// EXPECT-WARNING: Unused return value of 'ge'
// A constraint built in a lambda and not added. The compiler reports it with another diagnostic than a dropped
// statement (RETURN_VALUE_NOT_USED_COERCION), so a Kotlin version may report the one and not the other.
import xyz.faber.z3.*

fun case(xs: List<IntTerm>) {
    xs.forEach { it ge 0 }
}
