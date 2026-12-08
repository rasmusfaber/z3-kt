@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.AlgebraicNum
import com.microsoft.z3.Expr
import com.microsoft.z3.Model
import com.microsoft.z3.Sort
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

/** A satisfying assignment. Reads always use model completion: a variable no constraint mentions reads as its sort's default. */
class Z3Model internal constructor(val z3: Z3, val raw: Model) {
    /** The value of a term, with the term's value type; for your own [Symbolic] class, whatever its `read` returns. */
    operator fun <V> get(term: Symbolic<V>): V {
        if (term is Term<*>) z3.own(term)   // also covers a term class of the user's, whose read the library did not write
        return term.read(this)
    }
    operator fun <V> get(terms: Iterable<Symbolic<V>>): List<V> = terms.map { get(it) }

    /**
     * [raw], the expression of [term], evaluated in this model with completion. Every read the library makes goes
     * through here, so `term.read(model)` is checked like `model[term]`: raw Z3 crashes the JVM on a foreign term.
     */
    internal fun <S : Sort> eval(term: Term<*>, raw: Expr<S>): Expr<S> {
        z3.own(term)
        return this.raw.eval(raw, true)
    }

    /** Exact: throws rather than truncate. */
    fun int(term: Symbolic<BigInteger>): Int = get(term).intValueExact()
    fun long(term: Symbolic<BigInteger>): Long = get(term).longValueExact()
    fun ints(terms: Iterable<Symbolic<BigInteger>>): List<Int> = terms.map { int(it) }
    fun longs(terms: Iterable<Symbolic<BigInteger>>): List<Long> = terms.map { long(it) }

    /** Works for any real value, including an irrational one, for which `model[term]` throws. */
    fun double(term: RealTerm): Double = when (val value = eval(term, term.raw)) {
        is AlgebraicNum -> value.toDouble()
        else -> rationalOf(value).toDouble()
    }

    override fun toString(): String = raw.toString()
}

/** An exact fraction in lowest terms, as read from a model. Becomes a term with `real.of(rational)`. */
class Rational private constructor(val num: BigInteger, val den: BigInteger) {
    companion object {
        /** Lowest terms, den > 0; den == 0 throws IllegalArgumentException. */
        operator fun invoke(num: BigInteger, den: BigInteger = BigInteger.ONE): Rational {
            require(den.signum() != 0) { "A Rational cannot have the denominator 0 (got $num/$den)." }
            val divisor = num.gcd(den) * BigInteger.valueOf(den.signum().toLong())   // carries den's sign: den / divisor > 0
            return Rational(num / divisor, den / divisor)
        }

        // invoke(..), not Rational(..): inside this class Rational(a, b) is the private constructor.
        operator fun invoke(num: Long, den: Long = 1): Rational = invoke(BigInteger.valueOf(num), BigInteger.valueOf(den))
    }

    /** ArithmeticException unless integral and in range. */
    fun toIntExact(): Int = whole().intValueExact()
    fun toLongExact(): Long = whole().longValueExact()
    fun toDouble(): Double = BigDecimal(num).divide(BigDecimal(den), MathContext.DECIMAL128).toDouble()

    private fun whole(): BigInteger = if (den == BigInteger.ONE) num else throw ArithmeticException("$this is not a whole number.")

    override fun equals(other: Any?): Boolean = other is Rational && num == other.num && den == other.den
    override fun hashCode(): Int = 31 * num.hashCode() + den.hashCode()
    override fun toString(): String = if (den == BigInteger.ONE) "$num" else "$num/$den"
}
