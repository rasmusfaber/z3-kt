// EXPECT-ERROR: Cannot infer type for type parameter 'V'
// A vector is of Int or Real terms only. The compiler's first line advises the wrong fix, which the README says.
import xyz.faber.z3.*

fun Z3.case() = int8.vec("b", 2)
