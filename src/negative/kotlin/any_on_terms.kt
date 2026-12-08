// EXPECT-ERROR: expected 'Boolean', actual 'BoolTerm'
// No library function is named any: the stdlib one wants a Kotlin Boolean per element. Write anyOf(list).
import xyz.faber.z3.*

fun case(s: Z3Solver, xs: List<IntTerm>) {
    s.add(xs.any { it gt 0 })
}
