// EXPECT-OK
// z3 { } and scoped { } pass the block's result on: a block that ends in a call whose result may be ignored does not warn.
import xyz.faber.z3.*

fun case(s: Z3Solver, x: IntTerm, found: MutableList<Outcome>): Int {
    s.scoped { s.add(x gt 3); found.add(s.solve()) }
    z3 { found.add(solver().solve()) }
    val size: Int
    z3 { size = found.size }
    return size
}
