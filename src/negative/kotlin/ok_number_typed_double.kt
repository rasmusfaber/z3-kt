// EXPECT-OK
// A Double hidden behind the type Number compiles; it is rejected when the line runs.
import xyz.faber.z3.*

fun case(r: RealTerm): RealTerm {
    val half: Number = 0.5
    return r + half
}
