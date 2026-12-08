// EXPECT-ERROR: expected 'Boolean', actual 'BoolTerm'
// No library function is named all: the stdlib one wants a Kotlin Boolean per element. Write allOf(list).
import xyz.faber.z3.*

fun case(s: Z3Solver, xs: List<IntTerm>) {
    s.add(xs.all { it gt 0 })
}
