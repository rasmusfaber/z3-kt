// EXPECT-WARNING: Unused return value of 'unaryMinus'
// A continuation line starting with `- y` is a separate, unused expression.
import xyz.faber.z3.*

fun case(x: IntTerm, y: IntTerm): IntTerm {
    val d = x
        - y
    return d
}
