@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.Expr

/** A term, or your own class made of terms, that reads back from a model as a [V]. */
fun interface Symbolic<out V> {
    fun read(model: Z3Model): V
}

/**
 * A Z3 expression that carries its [Z3]. [V] is the Kotlin type it reads back as.
 * Not `Comparable`. Equality is structural: two terms are equal when Z3 says they are the same expression. It looks
 * at the raw expression only, so a signed and an unsigned view of the same bits (`b` and `b.toUnsigned()`) are equal.
 */
abstract class Term<out V>(val z3: Z3) : Symbolic<V> {
    /** The raw Z3 expression. */
    abstract val raw: Expr<*>

    /** A term of this class around another raw expression; lets `ite` work for term classes the library does not know. */
    abstract fun wrap(raw: Expr<*>): Term<V>

    override fun equals(other: Any?): Boolean = other is Term<*> && raw == other.raw
    override fun hashCode(): Int = raw.hashCode()
    override fun toString(): String = raw.toString()

    @Deprecated(NO_ORDER, level = DeprecationLevel.ERROR)
    operator fun compareTo(other: Any?): Int = TODO()
}
