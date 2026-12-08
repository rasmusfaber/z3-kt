@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.Expr
import java.math.BigInteger

// Shared helpers that take the context from an operand, so a helper function that only combines terms needs no Z3.

/**
 * The run-time check of `ite`, `equal` and `distinct`, which take terms of any class. Without it Z3 converts in
 * silence (an Int beside a Real becomes `to_real`, a Bool beside an Int an `ite`) and knows nothing of signedness.
 */
internal fun sameSort(a: Term<*>, b: Term<*>) {
    // First, and without showing the terms: their toString is a raw call, which throws when a term's Z3 is closed.
    require(a.z3 === b.z3) { "The two terms belong to different Z3s: a term is combined only with terms of the Z3 that made it." }
    val other = if (a is BvTerm<*> && b is BvTerm<*>) a.operand(b) else b.raw   // two bit-vectors: signedness too
    require(a.raw.sort == other.sort) {
        "ite, equal and distinct need terms of one sort that belong to one Z3, but $a has sort ${a.raw.sort} and " +
            "$b has sort ${b.raw.sort}. Convert one first, as in x.toReal(), r.floor() or p.toInt()."
    }
}

/**
 * The run-time check of a typed slot of an array or a function: [term]'s raw expression, once its sort and width
 * (by [Vars.wrap]) and its signedness (by [sameSort]) are known to be this sort object's. The compiler cannot make
 * the check for sbits/ubits terms, which share one static type.
 */
internal fun <T : Term<*>> Vars<T>.argument(term: T): Expr<*> {
    sameSort(wrap(term.raw), term)
    return term.raw
}

/** Generic over any term class, so sort, width and signedness of the two branches are checked when the line runs. */
fun <T : Term<*>> ite(condition: BoolTerm, then: T, otherwise: T): T {
    sameSort(then, otherwise)
    @Suppress("UNCHECKED_CAST")   // wrap returns a term of then's own class
    return then.wrap(then.z3.ctx.mkITE(condition.raw, then.raw, otherwise.raw)) as T
}

// Either branch may be a literal.
fun <T : ArithTerm<T, *>> ite(condition: BoolTerm, then: T, otherwise: Number): T = ite(condition, then, then.lit(otherwise))
fun <T : ArithTerm<T, *>> ite(condition: BoolTerm, then: Number, otherwise: T): T = ite(condition, otherwise.lit(then), otherwise)
fun <V : Any> ite(condition: BoolTerm, then: BvTerm<V>, otherwise: V): BvTerm<V> = ite(condition, then, then.sort.of(otherwise))
fun <V : Any> ite(condition: BoolTerm, then: V, otherwise: BvTerm<V>): BvTerm<V> = ite(condition, otherwise.sort.of(then), otherwise)
fun ite(condition: BoolTerm, then: BvTerm<BigInteger>, otherwise: Number): BvTerm<BigInteger> =
    ite(condition, then, then.sort.lit(otherwise))
fun ite(condition: BoolTerm, then: Number, otherwise: BvTerm<BigInteger>): BvTerm<BigInteger> =
    ite(condition, otherwise.sort.lit(then), otherwise)
fun <E : Enum<E>> ite(condition: BoolTerm, then: EnumTerm<E>, otherwise: E): EnumTerm<E> = ite(condition, then, then.sort.of(otherwise))
fun <E : Enum<E>> ite(condition: BoolTerm, then: E, otherwise: EnumTerm<E>): EnumTerm<E> = ite(condition, otherwise.sort.of(then), otherwise)

@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR)
fun <T : ArithTerm<T, *>> ite(condition: BoolTerm, then: T, otherwise: Double): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR)
fun <T : ArithTerm<T, *>> ite(condition: BoolTerm, then: T, otherwise: Float): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR)
fun <T : ArithTerm<T, *>> ite(condition: BoolTerm, then: Double, otherwise: T): T = TODO()
@Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR)
fun <T : ArithTerm<T, *>> ite(condition: BoolTerm, then: Float, otherwise: T): T = TODO()

fun allOf(first: BoolTerm, vararg more: BoolTerm): BoolTerm = first.z3.allOf(listOf(first, *more))
fun anyOf(first: BoolTerm, vararg more: BoolTerm): BoolTerm = first.z3.anyOf(listOf(first, *more))

/** The sorts of the terms are checked when the line runs. */
fun distinct(first: Term<*>, vararg more: Term<*>): BoolTerm = first.z3.distinct(listOf(first, *more))

/**
 * Equality for generic helpers: any two terms, with sort, width and signedness checked when the line runs.
 * Deliberately not an `eq` overload on [Term], which would make `x eq p` compile.
 */
fun equal(a: Term<*>, b: Term<*>): BoolTerm {
    sameSort(a, b)
    return BoolTerm(a.z3, a.z3.ctx.mkEq(a.raw, b.raw))
}

fun <T : ArithTerm<T, *>> abs(x: T): T = ite(x ge 0, x, -x)
fun <T : ArithTerm<T, *>> min(a: T, b: T): T = ite(a le b, a, b)
fun <T : ArithTerm<T, *>> max(a: T, b: T): T = ite(a ge b, a, b)
