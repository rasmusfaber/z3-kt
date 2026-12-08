@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.BoolSort
import com.microsoft.z3.Expr

class BoolTerm internal constructor(z3: Z3, override val raw: Expr<BoolSort>) : Term<Boolean>(z3) {
    override fun wrap(raw: Expr<*>): BoolTerm = z3.bool.wrap(raw)
    /** Throws when Z3 leaves the term unevaluated, as it does for a quantified formula. */
    override fun read(model: Z3Model): Boolean {
        val value = model.eval(this, raw)
        return when {
            value.isTrue -> true
            value.isFalse -> false
            else -> throw ArithmeticException("$this did not evaluate to true or false: Z3 returned $value.")
        }
    }

    operator fun not(): BoolTerm = BoolTerm(z3, z3.ctx.mkNot(raw))
    infix fun and(other: BoolTerm): BoolTerm = BoolTerm(z3, z3.ctx.mkAnd(raw, other.raw))
    fun implies(other: BoolTerm): BoolTerm = BoolTerm(z3, z3.ctx.mkImplies(raw, other.raw))
    fun iff(other: BoolTerm): BoolTerm = BoolTerm(z3, z3.ctx.mkIff(raw, other.raw))
    fun xor(other: BoolTerm): BoolTerm = BoolTerm(z3, z3.ctx.mkXor(raw, other.raw))

    /** 1 when true, 0 when false. */
    fun toInt(): IntTerm = IntTerm(z3, z3.ctx.mkITE(raw, z3.ctx.mkInt(1), z3.ctx.mkInt(0)))

    @Deprecated(ONLY_AND, level = DeprecationLevel.ERROR)
    infix fun or(other: BoolTerm): BoolTerm = TODO()

    // `x gt 0 and y gt 0` is `((x gt 0) and y) gt 0`: this `and` gets y, a term that is not a constraint.
    @Deprecated(NEEDS_PARENTHESES, level = DeprecationLevel.ERROR)
    infix fun and(other: Term<*>): BoolTerm = TODO()

    @Deprecated(BOOL_EQ, level = DeprecationLevel.ERROR)
    infix fun eq(other: BoolTerm): BoolTerm = TODO()
}

// The infix forms of implies, iff and xor must be extensions: a second member with the same signature is a
// "Conflicting overloads" error. An infix call skips the non-infix member and lands here.

@Deprecated("implies $NOT_INFIX a.implies(b).", level = DeprecationLevel.ERROR)
infix fun BoolTerm.implies(other: BoolTerm): BoolTerm = TODO()

@Deprecated("iff $NOT_INFIX a.iff(b).", level = DeprecationLevel.ERROR)
infix fun BoolTerm.iff(other: BoolTerm): BoolTerm = TODO()

@Deprecated("xor $NOT_INFIX a.xor(b).", level = DeprecationLevel.ERROR)
infix fun BoolTerm.xor(other: BoolTerm): BoolTerm = TODO()

// The second half of `x gt 0 and y gt 0`: a comparison applied to the constraint on its left.
@Deprecated(NEEDS_PARENTHESES, level = DeprecationLevel.ERROR) infix fun BoolTerm.lt(other: Any?): BoolTerm = TODO()
@Deprecated(NEEDS_PARENTHESES, level = DeprecationLevel.ERROR) infix fun BoolTerm.le(other: Any?): BoolTerm = TODO()
@Deprecated(NEEDS_PARENTHESES, level = DeprecationLevel.ERROR) infix fun BoolTerm.gt(other: Any?): BoolTerm = TODO()
@Deprecated(NEEDS_PARENTHESES, level = DeprecationLevel.ERROR) infix fun BoolTerm.ge(other: Any?): BoolTerm = TODO()
@Deprecated(NEEDS_PARENTHESES, level = DeprecationLevel.ERROR) infix fun BoolTerm.neq(other: Any?): BoolTerm = TODO()
