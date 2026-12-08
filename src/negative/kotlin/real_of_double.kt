// EXPECT-ERROR: A Double or Float is not an exact number
// A Double literal for a Real term; write real.of(BigDecimal("0.1")) or real.of(1) / 10.
import xyz.faber.z3.*

fun Z3.case() = real.of(0.1)
