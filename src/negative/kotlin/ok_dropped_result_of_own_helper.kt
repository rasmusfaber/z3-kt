// EXPECT-OK
// A result dropped by the user's own helper is reported only with -Xreturn-value-checker=full, not by default.
import xyz.faber.z3.*

fun positive(x: IntTerm) = x gt 0

fun case(x: IntTerm) {
    positive(x)
}
