// EXPECT-ERROR: actual type is 'Int', but 'Term<*>' was expected
// Either branch of ite may be a literal, not both: there would be no term to take the sort from.
import xyz.faber.z3.*

fun case(c: BoolTerm) = ite(c, 1, 0)
