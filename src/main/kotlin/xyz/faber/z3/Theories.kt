@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.ArraySort
import com.microsoft.z3.EnumSort
import com.microsoft.z3.Expr
import com.microsoft.z3.Sort

/** An array from [I] to [E]. An element read is typed; the whole array reads back as the raw model value. */
class ArrayTerm<I : Term<*>, E : Term<*>> internal constructor(
    private val sort: Vars<ArrayTerm<I, E>>,
    private val indexSort: Vars<I>,
    private val element: Vars<E>,
    override val raw: Expr<*>,
) : Term<Expr<*>>(sort.z3) {
    override fun wrap(raw: Expr<*>): ArrayTerm<I, E> = sort.wrap(raw)
    override fun read(model: Z3Model): Expr<*> = model.eval(this, raw)

    // Z3's generics want the index and element sorts spelt out, which an Expr<*> cannot do. The sort object checked
    // that raw is an array of this sort, and I and E are the term classes of its index and element sorts.
    @Suppress("UNCHECKED_CAST")
    private val array: Expr<ArraySort<Sort, Sort>> get() = raw as Expr<ArraySort<Sort, Sort>>
    // An index or an element goes through its sort object's check first: the compiler cannot tell sbits from ubits.
    @Suppress("UNCHECKED_CAST")
    private fun <T : Term<*>> untyped(slot: Vars<T>, term: T): Expr<Sort> = slot.argument(term) as Expr<Sort>

    operator fun get(index: I): E = element.wrap(z3.ctx.mkSelect(array, untyped(indexSort, index)))
    fun store(index: I, value: E): ArrayTerm<I, E> =
        ArrayTerm(sort, indexSort, element, z3.ctx.mkStore(array, untyped(indexSort, index), untyped(element, value)))
    infix fun eq(other: ArrayTerm<I, E>): BoolTerm = BoolTerm(z3, z3.ctx.mkEq(raw, other.raw))
    infix fun neq(other: ArrayTerm<I, E>): BoolTerm = !eq(other)
}

/** A term of a Z3 enumeration sort built from the Kotlin enum [E]; reads back as an [E]. */
class EnumTerm<E : Enum<E>> internal constructor(internal val sort: EnumVars<E>, override val raw: Expr<EnumSort<E>>) : Term<E>(sort.z3) {
    override fun wrap(raw: Expr<*>): EnumTerm<E> = sort.wrap(raw)
    override fun read(model: Z3Model): E = sort.valueOf(model.eval(this, raw))

    infix fun eq(other: EnumTerm<E>): BoolTerm = BoolTerm(z3, z3.ctx.mkEq(raw, other.raw))
    infix fun eq(other: E): BoolTerm = eq(sort.of(other))
    infix fun neq(other: EnumTerm<E>): BoolTerm = !eq(other)
    infix fun neq(other: E): BoolTerm = neq(sort.of(other))
}

/** A term of a sort the library has no class for (strings, sets, datatypes, ...). Built with raw `ctx.mk...` calls. */
class AnyTerm<S : Sort> internal constructor(private val sort: AnyVars<S>, override val raw: Expr<S>) : Term<Expr<S>>(sort.z3) {
    override fun wrap(raw: Expr<*>): AnyTerm<S> = sort.wrap(raw)
    override fun read(model: Z3Model): Expr<S> = model.eval(this, raw)

    infix fun eq(other: AnyTerm<S>): BoolTerm = BoolTerm(z3, z3.ctx.mkEq(raw, other.raw))
    infix fun neq(other: AnyTerm<S>): BoolTerm = !eq(other)
}
