// EXPECT-ERROR: 'infix' modifier is required on 'fun emod
// emod is a method: as infix, `x emod 10 + 3` would mean `x emod 13`.
import xyz.faber.z3.*

fun case(x: IntTerm) = x emod 10 + 3
