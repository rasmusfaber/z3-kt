// EXPECT-OK
// sbits and ubits terms share one static type: signedness and width are checked when the line runs.
import xyz.faber.z3.*

fun Z3.case() = listOf(sbits(8)("p") lt ubits(8)("q"), sbits(8)("a") eq sbits(16)("b"))
