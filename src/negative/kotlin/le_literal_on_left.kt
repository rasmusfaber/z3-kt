// EXPECT-ERROR: Actual receiver type is 'Int'
// Comparisons take the number on the right.
import xyz.faber.z3.*

fun case(x: IntTerm) = 0 le x
