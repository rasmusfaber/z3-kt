// EXPECT-OK
// On sbits/ubits terms a literal is a Number checked when the line runs, so a Double compiles here and must throw at run time.
import xyz.faber.z3.*
import java.math.BigInteger

fun case(w: BvTerm<BigInteger>): BvTerm<BigInteger> = w + 1.5
