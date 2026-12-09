// EXPECT-OK
// An argument that takes its type from the parameter still does: model.int and its siblings take integers before anything else.
import xyz.faber.z3.*

fun ofLambda(m: Z3Model, x: IntTerm): Long = m.int { it[x] } + m.long { it[x] }
fun ofBuiltList(m: Z3Model, x: IntTerm): List<Int> = m.ints(buildList { add(x) })
fun ofEmptyList(m: Z3Model): List<Int> = m.ints(emptyList())
fun longsOfEmptyList(m: Z3Model): List<Long> = m.longs(emptyList())
