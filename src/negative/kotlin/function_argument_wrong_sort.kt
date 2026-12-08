// EXPECT-ERROR: actual type is 'RealTerm', but 'IntTerm' was expected
// A function is typed by its argument and result sorts: f(x) is typed.
import xyz.faber.z3.*

fun case(f: Fun1<IntTerm, IntTerm>, r: RealTerm) = f(r)
