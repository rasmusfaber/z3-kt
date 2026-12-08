// EXPECT-WARNING: Unused return value of 'gt'
// A constraint built as the last line of a scoped block and not added.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm) {
    s.scoped { x gt 2 }
}
