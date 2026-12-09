// EXPECT-WARNING: Unused return value of 'eq'
// A vector constraint built and not added.
import xyz.faber.z3.*

fun case(s: Z3Solver, a: IntVec, b: IntVec) {
    a eq b
    s.add(a neq b)
}
