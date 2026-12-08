// EXPECT-ERROR: actual type is 'Rational', but 'RealTerm' was expected
// A Rational is not an operand; it becomes a term with real.of(rational).
import xyz.faber.z3.*

fun case(r: RealTerm, half: Rational) = r eq half
