// EXPECT-OK
// From 0.2.0 on model.long and model.int read a real as a whole number, exactly: they throw for a fraction and never truncate.
import xyz.faber.z3.*

fun case(m: Z3Model, r: RealTerm): Long = m.long(r) + m.int(r)
