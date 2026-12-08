// EXPECT-OK
// bool.of takes a Kotlin Boolean on purpose (a literal is needed), so a host == wrapped in it compiles and asserts a constant.
import xyz.faber.z3.*

fun case(z: Z3, s: Z3Solver, x: IntTerm, y: IntTerm) {
    s.add(z.bool.of(x == y))
}
