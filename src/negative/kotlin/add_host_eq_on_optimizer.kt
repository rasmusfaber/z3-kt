// EXPECT-ERROR: Write a eq b, a neq b, a lt b, x inRange 1..9, allOf(a, b).
// The poisoned add lives on Engine, so the optimizer has it too.
import xyz.faber.z3.*

fun case(o: Z3Optimizer, x: IntTerm, y: IntTerm) {
    o.add(x == y)
}
