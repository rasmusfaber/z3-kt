// EXPECT-WARNING: Unused return value of 'gt'
// A constraint built and not added.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm) {
    x gt 0
    s.add(x lt 9)
}
