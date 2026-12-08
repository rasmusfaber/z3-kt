// EXPECT-ERROR: actual type is 'RealTerm', but 'IntTerm' was expected
// An array is typed by its index and element sorts.
import xyz.faber.z3.*

fun case(mem: ArrayTerm<IntTerm, IntTerm>, r: RealTerm) = mem[r]
