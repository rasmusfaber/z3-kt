// EXPECT-OK
// An argument that takes its type from the parameter is not ambiguous: model.int and its siblings take integers before anything else.
import xyz.faber.z3.*

fun ofBuiltList(m: Z3Model, x: IntTerm): List<Int> = m.ints(buildList { add(x) })
