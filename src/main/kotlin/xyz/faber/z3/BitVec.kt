@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.BitVecExpr
import com.microsoft.z3.BitVecSort
import com.microsoft.z3.BoolSort
import com.microsoft.z3.Expr
import java.math.BigInteger

/**
 * A bit-vector that wraps at the width of its [sort]. [V] carries width and signedness for the eight standard sorts
 * (`BvTerm<Long>` is `int64`, `BvTerm<ULong>` is `uint64`); every `sbits`/`ubits` term is a `BvTerm<BigInteger>`.
 * A literal operand goes on the right and has type [V].
 */
class BvTerm<V : Any> internal constructor(val sort: BvVars<V>, override val raw: Expr<BitVecSort>) : Term<V>(sort.z3) {
    override fun wrap(raw: Expr<*>): BvTerm<V> = sort.wrap(raw)
    override fun read(model: Z3Model): V = sort.valueOf(model.eval(this, raw))

    private val ctx get() = z3.ctx
    private fun term(raw: Expr<BitVecSort>) = BvTerm(sort, raw)
    private fun bool(raw: Expr<BoolSort>) = BoolTerm(z3, raw)

    /**
     * [other]'s raw expression, once its width and signedness are known to be this term's. Every binary operator and
     * comparison takes its operand through here, and so does [sameSort] for the generic helpers: all sbits/ubits terms
     * share one static type, so the compiler lets `signed lt unsigned` through, and Z3 knows nothing of signedness.
     */
    internal fun operand(other: BvTerm<*>): Expr<BitVecSort> {
        require(sort.width == other.sort.width && sort.signed == other.sort.signed) {
            "The left operand has ${sort.description} and the right operand ${other.sort.description}: an operator or comparison " +
                "needs the same width and signedness on both sides. Convert one with toSigned(), toUnsigned(), " +
                "zeroExtend(bits), signExtend(bits), extract(high, low) or convertTo(sort)."
        }
        return other.raw
    }

    /** A constant shift count as a term of this sort. */
    private fun count(n: Int): BvTerm<V> {
        require(n in 0 until sort.width) { "A constant shift count on a term of ${sort.description} must be in 0 until ${sort.width}, but it is $n." }
        return sort.lit(n)   // always in range: width - 1 fits in a signed bit-vector of that width
    }

    // The same for signed and unsigned.
    operator fun unaryMinus(): BvTerm<V> = term(ctx.mkBVNeg(raw))
    fun inv(): BvTerm<V> = term(ctx.mkBVNot(raw))
    operator fun plus(other: BvTerm<V>): BvTerm<V> = term(ctx.mkBVAdd(raw, operand(other)))
    operator fun plus(other: V): BvTerm<V> = plus(sort.of(other))
    operator fun minus(other: BvTerm<V>): BvTerm<V> = term(ctx.mkBVSub(raw, operand(other)))
    operator fun minus(other: V): BvTerm<V> = minus(sort.of(other))
    operator fun times(other: BvTerm<V>): BvTerm<V> = term(ctx.mkBVMul(raw, operand(other)))
    operator fun times(other: V): BvTerm<V> = times(sort.of(other))
    infix fun and(other: BvTerm<V>): BvTerm<V> = term(ctx.mkBVAND(raw, operand(other)))
    infix fun and(other: V): BvTerm<V> = and(sort.of(other))
    infix fun or(other: BvTerm<V>): BvTerm<V> = term(ctx.mkBVOR(raw, operand(other)))
    infix fun or(other: V): BvTerm<V> = or(sort.of(other))
    infix fun xor(other: BvTerm<V>): BvTerm<V> = term(ctx.mkBVXOR(raw, operand(other)))
    infix fun xor(other: V): BvTerm<V> = xor(sort.of(other))
    infix fun eq(other: BvTerm<V>): BoolTerm = bool(ctx.mkEq(raw, operand(other)))
    infix fun eq(other: V): BoolTerm = eq(sort.of(other))
    infix fun neq(other: BvTerm<V>): BoolTerm = !eq(other)
    infix fun neq(other: V): BoolTerm = neq(sort.of(other))

    // A constant shift count is an Int for every sort and must be in 0 until width.
    infix fun shl(count: BvTerm<V>): BvTerm<V> = term(ctx.mkBVSHL(raw, operand(count)))
    infix fun shl(count: Int): BvTerm<V> = shl(count(count))
    infix fun ushr(count: BvTerm<V>): BvTerm<V> = term(ctx.mkBVLSHR(raw, operand(count)))
    infix fun ushr(count: Int): BvTerm<V> = ushr(count(count))

    // These follow the signedness of the sort. Division by zero does not throw: it has SMT-LIB's value.
    infix fun shr(count: BvTerm<V>): BvTerm<V> =
        operand(count).let { term(if (sort.signed) ctx.mkBVASHR(raw, it) else ctx.mkBVLSHR(raw, it)) }
    infix fun shr(count: Int): BvTerm<V> = shr(count(count))
    operator fun div(other: BvTerm<V>): BvTerm<V> =
        operand(other).let { term(if (sort.signed) ctx.mkBVSDiv(raw, it) else ctx.mkBVUDiv(raw, it)) }
    operator fun div(other: V): BvTerm<V> = div(sort.of(other))
    /** Takes the sign of the dividend, as Kotlin's `%` does. */
    operator fun rem(other: BvTerm<V>): BvTerm<V> =
        operand(other).let { term(if (sort.signed) ctx.mkBVSRem(raw, it) else ctx.mkBVURem(raw, it)) }
    operator fun rem(other: V): BvTerm<V> = rem(sort.of(other))
    infix fun lt(other: BvTerm<V>): BoolTerm =
        operand(other).let { bool(if (sort.signed) ctx.mkBVSLT(raw, it) else ctx.mkBVULT(raw, it)) }
    infix fun lt(other: V): BoolTerm = lt(sort.of(other))
    infix fun le(other: BvTerm<V>): BoolTerm =
        operand(other).let { bool(if (sort.signed) ctx.mkBVSLE(raw, it) else ctx.mkBVULE(raw, it)) }
    infix fun le(other: V): BoolTerm = le(sort.of(other))
    infix fun gt(other: BvTerm<V>): BoolTerm =
        operand(other).let { bool(if (sort.signed) ctx.mkBVSGT(raw, it) else ctx.mkBVUGT(raw, it)) }
    infix fun gt(other: V): BoolTerm = gt(sort.of(other))
    infix fun ge(other: BvTerm<V>): BoolTerm =
        operand(other).let { bool(if (sort.signed) ctx.mkBVSGE(raw, it) else ctx.mkBVUGE(raw, it)) }
    infix fun ge(other: V): BoolTerm = ge(sort.of(other))

    // These change the width, so the result is an sbits/ubits term; convertTo is the checked way back.

    /** [raw], which has another width than this term, under this term's signedness. */
    private fun resized(raw: BitVecExpr): BvTerm<BigInteger> =
        BvTerm(if (sort.signed) z3.sbits(raw.sortSize) else z3.ubits(raw.sortSize), raw)

    /** Bits [high] down to [low], both included; bit 0 is the lowest. */
    fun extract(high: Int, low: Int): BvTerm<BigInteger> {
        require(low in 0..high && high < sort.width) {   // raw Z3 accepts a negative low and builds a term of high - low + 1 bits
            "extract(high, low) needs 0 <= low <= high < ${sort.width} on a term of ${sort.description}, but it is extract($high, $low)."
        }
        return resized(ctx.mkExtract(high, low, raw))
    }

    /** This term's bits above [other]'s. The two may differ in width and signedness; the result has this term's signedness. */
    fun concat(other: BvTerm<*>): BvTerm<BigInteger> = resized(ctx.mkConcat(raw, other.raw))
    fun zeroExtend(bits: Int): BvTerm<BigInteger> = resized(ctx.mkZeroExt(bits, raw))
    fun signExtend(bits: Int): BvTerm<BigInteger> = resized(ctx.mkSignExt(bits, raw))
    /** The same bits as a term of [sort], which must have this term's width; the signedness becomes [sort]'s. */
    fun <W : Any> convertTo(sort: BvVars<W>): BvTerm<W> = sort.wrap(raw)
}

// toSigned() and toUnsigned() reinterpret the same bits. The result type depends on V, so they are extensions.

@JvmName("toUnsigned8") fun BvTerm<Byte>.toUnsigned(): BvTerm<UByte> = BvTerm(z3.uint8, raw)
@JvmName("toUnsigned16") fun BvTerm<Short>.toUnsigned(): BvTerm<UShort> = BvTerm(z3.uint16, raw)
@JvmName("toUnsigned32") fun BvTerm<Int>.toUnsigned(): BvTerm<UInt> = BvTerm(z3.uint32, raw)
@JvmName("toUnsigned64") fun BvTerm<Long>.toUnsigned(): BvTerm<ULong> = BvTerm(z3.uint64, raw)
@JvmName("toUnsignedBits") fun BvTerm<BigInteger>.toUnsigned(): BvTerm<BigInteger> = BvTerm(z3.ubits(sort.width), raw)
@JvmName("toSigned8") fun BvTerm<UByte>.toSigned(): BvTerm<Byte> = BvTerm(z3.int8, raw)
@JvmName("toSigned16") fun BvTerm<UShort>.toSigned(): BvTerm<Short> = BvTerm(z3.int16, raw)
@JvmName("toSigned32") fun BvTerm<UInt>.toSigned(): BvTerm<Int> = BvTerm(z3.int32, raw)
@JvmName("toSigned64") fun BvTerm<ULong>.toSigned(): BvTerm<Long> = BvTerm(z3.int64, raw)
@JvmName("toSignedBits") fun BvTerm<BigInteger>.toSigned(): BvTerm<BigInteger> = BvTerm(z3.sbits(sort.width), raw)

// On sbits/ubits terms a literal is any Kotlin integer, range-checked when the line runs.

operator fun BvTerm<BigInteger>.plus(other: Number): BvTerm<BigInteger> = plus(sort.lit(other))
operator fun BvTerm<BigInteger>.minus(other: Number): BvTerm<BigInteger> = minus(sort.lit(other))
operator fun BvTerm<BigInteger>.times(other: Number): BvTerm<BigInteger> = times(sort.lit(other))
operator fun BvTerm<BigInteger>.div(other: Number): BvTerm<BigInteger> = div(sort.lit(other))
operator fun BvTerm<BigInteger>.rem(other: Number): BvTerm<BigInteger> = rem(sort.lit(other))
infix fun BvTerm<BigInteger>.and(other: Number): BvTerm<BigInteger> = and(sort.lit(other))
infix fun BvTerm<BigInteger>.or(other: Number): BvTerm<BigInteger> = or(sort.lit(other))
infix fun BvTerm<BigInteger>.xor(other: Number): BvTerm<BigInteger> = xor(sort.lit(other))
infix fun BvTerm<BigInteger>.eq(other: Number): BoolTerm = eq(sort.lit(other))
infix fun BvTerm<BigInteger>.neq(other: Number): BoolTerm = neq(sort.lit(other))
infix fun BvTerm<BigInteger>.lt(other: Number): BoolTerm = lt(sort.lit(other))
infix fun BvTerm<BigInteger>.le(other: Number): BoolTerm = le(sort.lit(other))
infix fun BvTerm<BigInteger>.gt(other: Number): BoolTerm = gt(sort.lit(other))
infix fun BvTerm<BigInteger>.ge(other: Number): BoolTerm = ge(sort.lit(other))
