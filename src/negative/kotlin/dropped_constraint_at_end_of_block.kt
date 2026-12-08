// EXPECT-WARNING: Unused return value of 'gt'
// A constraint built as the last line of a z3 block whose result nobody uses.
import xyz.faber.z3.*

fun case() {
    z3 { val x by int; x gt 1 }
}
