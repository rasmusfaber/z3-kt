// EXPECT-ERROR: Operator '==' cannot be applied to 'IntTerm' and 'Int'
// == between a term and a number is rejected by Kotlin itself.
import xyz.faber.z3.*

fun case(x: IntTerm) = x == 5
