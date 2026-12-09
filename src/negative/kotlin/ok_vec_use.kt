// EXPECT-OK
// Every operator of a vector, a read, and a list function through terms.
import xyz.faber.z3.*

fun Z3.case(s: Z3Solver) {
    val a = int.vec("a", 2); val b = int.vec("b", 2); val r = real.vec("r", 2)
    val t by int; val k by real
    val c by named { int.vec(it, 2) }
    s.add(a + b eq c, a - b eq -c, a * 2 eq 2 * b, a * t eq t * b, a neq int.vecOf(0, 0))
    s.add(r * k eq k * r, r + r neq real.vecOf(1, 2), a[0] + a.terms.sum() eq a.size, TermVec(listOf(t, t)) eq a)
    val m = s.solve().modelOrThrow()
    println(m[a] + m[listOf(a, b)].flatten() + m.ints(a.terms))
    println(m[r])
}
