// EXPECT-OK
// On sbits/ubits terms a literal is any Kotlin integer, range-checked when the line runs.
import xyz.faber.z3.*
import java.math.BigInteger

fun Z3.case(): List<Term<*>> {
    val w = sbits(12)("w")
    return listOf(w + 3, w * 70_000L, w and 0xFF, w le 5, w eq BigInteger.ONE)
}
