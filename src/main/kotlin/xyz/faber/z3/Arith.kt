@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.AlgebraicNum
import com.microsoft.z3.ArithSort
import com.microsoft.z3.Expr
import com.microsoft.z3.IntNum
import com.microsoft.z3.IntSort
import com.microsoft.z3.RatNum
import com.microsoft.z3.RealSort
import java.math.BigDecimal
import java.math.BigInteger

/**
 * Everything Int and Real terms share, written once. [T] is the term class itself, so `x + r` (Int with Real) has
 * no overload to land on. An operand is a term of the same class or a Kotlin number; a Double or Float does not compile.
 */
sealed class ArithTerm<T : ArithTerm<T, V>, V>(z3: Z3) : Term<V>(z3) {
    abstract override fun wrap(raw: Expr<*>): T

    // IntTerm and RealTerm are the only subclasses, and their constructors take an Int or a Real expression.
    @Suppress("UNCHECKED_CAST")
    private val arith: Expr<ArithSort> get() = raw as Expr<ArithSort>

    /** The one place where a Kotlin number becomes a term of this term's sort: exact, or IllegalArgumentException. */
    internal fun lit(n: Number): T = wrap(z3.numeral(n, arith.sort))

    operator fun unaryMinus(): T = wrap(z3.ctx.mkUnaryMinus(arith))

    operator fun plus(other: T): T = wrap(z3.ctx.mkAdd(arith, other.arith))
    operator fun plus(other: Number): T = plus(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun plus(other: Double): T = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun plus(other: Float): T = TODO()

    operator fun minus(other: T): T = wrap(z3.ctx.mkSub(arith, other.arith))
    operator fun minus(other: Number): T = minus(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun minus(other: Double): T = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun minus(other: Float): T = TODO()

    operator fun times(other: T): T = wrap(z3.ctx.mkMul(arith, other.arith))
    operator fun times(other: Number): T = times(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun times(other: Double): T = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun times(other: Float): T = TODO()

    infix fun eq(other: T): BoolTerm = BoolTerm(z3, z3.ctx.mkEq(raw, other.raw))
    infix fun eq(other: Number): BoolTerm = eq(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun eq(other: Double): BoolTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun eq(other: Float): BoolTerm = TODO()

    infix fun neq(other: T): BoolTerm = !eq(other)
    infix fun neq(other: Number): BoolTerm = neq(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun neq(other: Double): BoolTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun neq(other: Float): BoolTerm = TODO()

    infix fun lt(other: T): BoolTerm = BoolTerm(z3, z3.ctx.mkLt(arith, other.arith))
    infix fun lt(other: Number): BoolTerm = lt(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun lt(other: Double): BoolTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun lt(other: Float): BoolTerm = TODO()

    infix fun le(other: T): BoolTerm = BoolTerm(z3, z3.ctx.mkLe(arith, other.arith))
    infix fun le(other: Number): BoolTerm = le(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun le(other: Double): BoolTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun le(other: Float): BoolTerm = TODO()

    infix fun gt(other: T): BoolTerm = BoolTerm(z3, z3.ctx.mkGt(arith, other.arith))
    infix fun gt(other: Number): BoolTerm = gt(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun gt(other: Double): BoolTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun gt(other: Float): BoolTerm = TODO()

    infix fun ge(other: T): BoolTerm = BoolTerm(z3, z3.ctx.mkGe(arith, other.arith))
    infix fun ge(other: Number): BoolTerm = ge(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun ge(other: Double): BoolTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) infix fun ge(other: Float): BoolTerm = TODO()

    /** `x inRange 1..9` replaces `x in 1..9`. Both ends are included. */
    infix fun <N> inRange(range: ClosedRange<N>): BoolTerm where N : Number, N : Comparable<N> =
        ge(range.start) and le(range.endInclusive)
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR)
    infix fun inRange(range: ClosedFloatingPointRange<*>): BoolTerm = TODO()
}

class IntTerm internal constructor(z3: Z3, override val raw: Expr<IntSort>) : ArithTerm<IntTerm, BigInteger>(z3) {
    override fun wrap(raw: Expr<*>): IntTerm = z3.int.wrap(raw)
    /** Throws when Z3 leaves the term unevaluated, as it does for the `floor` of an irrational value. */
    override fun read(model: Z3Model): BigInteger {
        val value = model.eval(this, raw)
        return (value as? IntNum)?.bigInteger
            ?: throw ArithmeticException("$this did not evaluate to an integer numeral: Z3 returned $value.")
    }

    // Methods, not infix: `x emod 10 + 3` would mean `x emod 13`.
    /** Euclidean quotient, Z3's `div`: -7 ediv 2 is -4. */
    fun ediv(other: IntTerm): IntTerm = wrap(z3.ctx.mkDiv(raw, other.raw))
    fun ediv(other: Number): IntTerm = ediv(lit(other))
    /** Euclidean remainder, Z3's `mod`: never negative. */
    fun emod(other: IntTerm): IntTerm = wrap(z3.ctx.mkMod(raw, other.raw))
    fun emod(other: Number): IntTerm = emod(lit(other))
    /** Truncating quotient, Kotlin's `/`: -7 tdiv 2 is -3. */
    fun tdiv(other: IntTerm): IntTerm {
        val ofNegative = -((-this).ediv(other))   // the two quotients agree unless the dividend is negative
        return wrap(z3.ctx.mkITE(ge(0).raw, ediv(other).raw, ofNegative.raw))
    }
    fun tdiv(other: Number): IntTerm = tdiv(lit(other))
    /** Truncating remainder, Kotlin's `%`: takes the sign of the dividend. */
    fun trem(other: IntTerm): IntTerm = this - other * tdiv(other)
    fun trem(other: Number): IntTerm = trem(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun ediv(other: Double): IntTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun ediv(other: Float): IntTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun emod(other: Double): IntTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun emod(other: Float): IntTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun tdiv(other: Double): IntTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun tdiv(other: Float): IntTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun trem(other: Double): IntTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun trem(other: Float): IntTerm = TODO()

    fun toReal(): RealTerm = RealTerm(z3, z3.ctx.mkInt2Real(raw))

    @Deprecated(NO_DIV, level = DeprecationLevel.ERROR) operator fun div(other: IntTerm): IntTerm = TODO()
    @Deprecated(NO_DIV, level = DeprecationLevel.ERROR) operator fun div(other: Number): IntTerm = TODO()
    @Deprecated(NO_DIV, level = DeprecationLevel.ERROR) operator fun rem(other: IntTerm): IntTerm = TODO()
    @Deprecated(NO_DIV, level = DeprecationLevel.ERROR) operator fun rem(other: Number): IntTerm = TODO()
}

class RealTerm internal constructor(z3: Z3, override val raw: Expr<RealSort>) : ArithTerm<RealTerm, Rational>(z3) {
    override fun wrap(raw: Expr<*>): RealTerm = z3.real.wrap(raw)
    /** Throws for an irrational value, with a message that names `model.double(term)`. */
    override fun read(model: Z3Model): Rational = rationalOf(model.eval(this, raw))

    operator fun div(other: RealTerm): RealTerm = wrap(z3.ctx.mkDiv(raw, other.raw))
    operator fun div(other: Number): RealTerm = div(lit(other))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun div(other: Double): RealTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun div(other: Float): RealTerm = TODO()

    fun floor(): IntTerm = IntTerm(z3, z3.ctx.mkReal2Int(raw))
}

/**
 * A Kotlin number as a numeral of [sort], exact or rejected, never rounded: Int takes a whole number, Real any
 * BigDecimal as well. Built from a string, not from a Long, so a large value stays exact.
 */
internal fun Z3.numeral(n: Number, sort: ArithSort): Expr<*> {
    val value = when (n) {
        is Byte, is Short, is Int, is Long -> BigDecimal.valueOf(n.toLong())
        is BigInteger -> BigDecimal(n)
        is BigDecimal -> n
        else -> null   // a Double or Float is not exact; any other Number has no known exact value
    }
    val whole = sort is IntSort
    require(value != null && (!whole || value.remainder(BigDecimal.ONE).signum() == 0)) {
        "$n (${n::class.simpleName}) is not an exact number of sort $sort. An Int term takes a whole number: Byte, Short, " +
            "Int, Long, BigInteger, or a BigDecimal without a fractional part. A Real term takes any BigDecimal as well."
    }
    return if (whole) ctx.mkInt(value.toBigIntegerExact().toString()) else ctx.mkReal(value.toPlainString())
}

/** A model's value for a Real term as an exact fraction. An irrational (algebraic) value has none. */
internal fun rationalOf(value: Expr<*>): Rational = when (value) {
    is RatNum -> Rational(value.bigIntNumerator, value.bigIntDenominator)
    is AlgebraicNum ->
        throw ArithmeticException("$value is not a fraction, so it has no exact Rational. Read an irrational value with model.double(term).")
    else -> throw ArithmeticException("The term did not evaluate to a number: Z3 returned $value.")
}

/**
 * An irrational model value as a Double. Z3 counts decimal places, not significant digits, and marks the cut-off
 * with a `?`: 340 places keep 17 significant digits for every value a Double can hold (the smallest is 4.9e-324).
 */
internal fun AlgebraicNum.toDouble(): Double = toDecimal(340).removeSuffix("?").toDouble()

// A number on the left: `2 * x`, `1 - r`. Comparisons take the number on the right only.

operator fun <T : ArithTerm<T, *>> Number.plus(other: T): T = other.lit(this) + other
operator fun <T : ArithTerm<T, *>> Number.minus(other: T): T = other.lit(this) - other
operator fun <T : ArithTerm<T, *>> Number.times(other: T): T = other.lit(this) * other
operator fun Number.div(other: RealTerm): RealTerm = other.lit(this) / other

@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun <T : ArithTerm<T, *>> Double.plus(other: T): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun <T : ArithTerm<T, *>> Double.minus(other: T): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun <T : ArithTerm<T, *>> Double.times(other: T): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun Double.div(other: RealTerm): RealTerm = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun <T : ArithTerm<T, *>> Float.plus(other: T): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun <T : ArithTerm<T, *>> Float.minus(other: T): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun <T : ArithTerm<T, *>> Float.times(other: T): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) operator fun Float.div(other: RealTerm): RealTerm = TODO()

@Deprecated(NO_DIV, level = DeprecationLevel.ERROR) operator fun Number.div(other: IntTerm): IntTerm = TODO()
@Deprecated(NO_DIV, level = DeprecationLevel.ERROR) operator fun Number.rem(other: IntTerm): IntTerm = TODO()
