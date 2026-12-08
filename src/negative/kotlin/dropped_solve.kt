// EXPECT-WARNING: Unused return value of 'solve'
// An outcome that nobody looks at.
import xyz.faber.z3.*

fun case(s: Z3Solver) {
    s.solve()
}
