// EXPECT-ERROR: actual type is 'BoolTerm', but 'Symbolic<Rational>' was expected
// model.int reads integers and whole reals; a boolean is read with model[b], or counted with b.toInt().
import xyz.faber.z3.*

fun case(m: Z3Model, b: BoolTerm) = m.int(b)
