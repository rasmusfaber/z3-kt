@file:MustUseReturnValues

package xyz.faber.z3

import java.math.BigInteger

/**
 * Int or Real terms that are used as one value, such as the coordinates of a point. `a + b`, `a - b`, `-a`, `a * 2`,
 * `t * a`, `a eq b` and `a neq b` work coordinate by coordinate, and `model[a]` is the list of the values.
 *
 * A vector combines only with a vector of the same sort, which the compiler checks, and of the same length, which is
 * checked when the line runs. A constant becomes a vector with `int.vecOf(1, 2)` or `real.vecOf(1, 2)`, a list of
 * terms with `TermVec(list)`. A vector has at least one coordinate.
 *
 * Not a `List`: on lists `+` joins and `-` removes elements, so `c eq xs - b` would compile and mean something else.
 */
class TermVec<T : ArithTerm<T, V>, V>(terms: List<T>) : Symbolic<List<V>> {
    /** The coordinates. The way to everything a list of terms does: `v.terms.sum()`, `model.ints(v.terms)`. */
    val terms: List<T> = terms.toList()   // a copy: what was checked here stays true when the caller's list changes

    init {
        require(this.terms.isNotEmpty()) { "A vector has at least one coordinate, but this one was given none." }
    }

    private fun <R> zip(other: TermVec<T, V>, op: (T, T) -> R): List<R> {
        require(size == other.size) {
            "The two vectors have $size and ${other.size} coordinates: a vector is combined only with a vector of the same length."
        }
        return terms.zip(other.terms, op)
    }

    val size: Int get() = terms.size
    operator fun get(index: Int): T = terms[index]

    operator fun unaryMinus(): TermVec<T, V> = TermVec(terms.map { -it })
    operator fun plus(other: TermVec<T, V>): TermVec<T, V> = TermVec(zip(other) { a, b -> a + b })
    operator fun minus(other: TermVec<T, V>): TermVec<T, V> = TermVec(zip(other) { a, b -> a - b })

    operator fun times(scalar: T): TermVec<T, V> = TermVec(terms.map { it * scalar })
    operator fun times(scalar: Number): TermVec<T, V> = TermVec(terms.map { it * scalar })
    @Deprecated(NO_DOUBLE_ON_VEC, level = DeprecationLevel.ERROR) operator fun times(scalar: Double): TermVec<T, V> = TODO()
    @Deprecated(NO_DOUBLE_ON_VEC, level = DeprecationLevel.ERROR) operator fun times(scalar: Float): TermVec<T, V> = TODO()

    infix fun eq(other: TermVec<T, V>): BoolTerm = terms[0].z3.allOf(zip(other) { a, b -> a eq b })

    /** Holds when at least one coordinate differs. */
    infix fun neq(other: TermVec<T, V>): BoolTerm = !eq(other)

    override fun read(model: Z3Model): List<V> = model[terms]

    override fun equals(other: Any?): Boolean = other is TermVec<*, *> && terms == other.terms
    override fun hashCode(): Int = terms.hashCode()
    override fun toString(): String = terms.toString()
}

typealias IntVec = TermVec<IntTerm, BigInteger>
typealias RealVec = TermVec<RealTerm, Rational>

/** `real.vec("p", 2)`: the variables `p_0` and `p_1` as a vector. `val p by named { real.vec(it, 2) }` names it after the property. */
fun <T : ArithTerm<T, V>, V> Vars<T>.vec(name: String, n: Int): TermVec<T, V> = TermVec(list(name, n))

/** `int.vecOf(3, 4)`: a vector of constants. A Double or Float is refused only when the line runs, unlike in `int.of(1.5)`. */
fun IntVars.vecOf(first: Number, vararg more: Number): IntVec = TermVec(listOf(first, *more).map { of(it) })
fun RealVars.vecOf(first: Number, vararg more: Number): RealVec = TermVec(listOf(first, *more).map { of(it) })

operator fun <T : ArithTerm<T, V>, V> Number.times(v: TermVec<T, V>): TermVec<T, V> = TermVec(v.terms.map { this * it })
operator fun <T : ArithTerm<T, V>, V> T.times(v: TermVec<T, V>): TermVec<T, V> = TermVec(v.terms.map { this * it })

@Deprecated(NO_DOUBLE_ON_VEC, level = DeprecationLevel.ERROR)
operator fun <T : ArithTerm<T, V>, V> Double.times(v: TermVec<T, V>): TermVec<T, V> = TODO()
@Deprecated(NO_DOUBLE_ON_VEC, level = DeprecationLevel.ERROR)
operator fun <T : ArithTerm<T, V>, V> Float.times(v: TermVec<T, V>): TermVec<T, V> = TODO()
