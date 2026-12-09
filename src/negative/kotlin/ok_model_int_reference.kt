// EXPECT-OK
// A reference to model.int is the reader of integers, with or without a type to go by.
import xyz.faber.z3.*

fun mapped(m: Z3Model, xs: List<IntTerm>): List<Int> = xs.map(m::int)
fun bound(m: Z3Model) = m::int
fun unbound() = Z3Model::long
