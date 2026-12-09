@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.BitVecNum
import com.microsoft.z3.BitVecSort
import com.microsoft.z3.BoolSort
import com.microsoft.z3.EnumSort
import com.microsoft.z3.Expr
import com.microsoft.z3.FuncDecl
import com.microsoft.z3.IntSort
import com.microsoft.z3.RealSort
import com.microsoft.z3.Sort
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

/**
 * A sort bound to its [Z3]: declares variables and wraps raw expressions. Open, so a term class the library lacks
 * can have its own sort object.
 */
abstract class Vars<T : Term<*>>(val z3: Z3) {
    /** The raw Z3 sort. */
    abstract val raw: Sort

    /** The way in for a raw expression. Checks the sort, and the width for bit-vectors. */
    abstract fun wrap(rawExpr: Expr<*>): T

    /**
     * [rawExpr] typed as an expression of this sort, or IllegalArgumentException: the check a `wrap` makes.
     * [S] is the caller's static type for [raw]. Sorts of two contexts are never equal, even when they print alike.
     */
    @Suppress("UNCHECKED_CAST")
    internal fun <S : Sort> typed(rawExpr: Expr<*>): Expr<S> {
        require(rawExpr.sort == raw) {
            "Expected an expression of sort $raw that belongs to this Z3, but $rawExpr has sort ${rawExpr.sort} " +
                "or belongs to another Z3."
        }
        return rawExpr as Expr<S>
    }

    /** `int("t$i")`: a variable with this name. Declaring a name twice in one [Z3] throws. */
    operator fun invoke(name: String): T {
        z3.declare(name)
        return wrap(z3.ctx.mkConst(name, raw))
    }

    /** A new variable that cannot collide; its generated name is entered in the registry. */
    fun fresh(prefix: String = "fresh"): T {
        while (true) {
            val constant = z3.ctx.mkFreshConst(prefix, raw)
            try {
                z3.declare(constant.funcDecl.name.toString())   // the name itself: the printed form is quoted when it has a space
            } catch (_: IllegalArgumentException) {
                continue   // Z3 generated a name that was already declared by hand: ask it for another
            }
            return wrap(constant)
        }
    }

    /** Variables `name_0` .. `name_{n-1}`. */
    fun list(name: String, n: Int): List<T> = List(n) { invoke("${name}_$it") }

    /** Variables `name_r_c`, as rows of columns. */
    fun grid(name: String, rows: Int, cols: Int): List<List<T>> =
        List(rows) { r -> List(cols) { c -> invoke("${name}_${r}_$c") } }

    /** `val x by int`: a variable named after the property. */
    operator fun provideDelegate(thisRef: Any?, property: KProperty<*>): ReadOnlyProperty<Any?, T> {
        val variable = invoke(property.name)   // declared once, here, not on every read of the property
        return ReadOnlyProperty { _, _ -> variable }
    }
}

class BoolVars internal constructor(z3: Z3) : Vars<BoolTerm>(z3) {
    override val raw: BoolSort get() = z3.ctx.boolSort

    override fun wrap(rawExpr: Expr<*>): BoolTerm = BoolTerm(z3, typed(rawExpr))

    fun of(literal: Boolean): BoolTerm = BoolTerm(z3, z3.ctx.mkBool(literal))
}

class IntVars internal constructor(z3: Z3) : Vars<IntTerm>(z3) {
    override val raw: IntSort get() = z3.ctx.intSort
    override fun wrap(rawExpr: Expr<*>): IntTerm = IntTerm(z3, typed(rawExpr))
    fun of(literal: Number): IntTerm = wrap(z3.numeral(literal, raw))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun of(literal: Double): IntTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun of(literal: Float): IntTerm = TODO()
}

class RealVars internal constructor(z3: Z3) : Vars<RealTerm>(z3) {
    override val raw: RealSort get() = z3.ctx.realSort
    override fun wrap(rawExpr: Expr<*>): RealTerm = RealTerm(z3, typed(rawExpr))
    fun of(literal: Number): RealTerm = wrap(z3.numeral(literal, raw))
    fun of(literal: Rational): RealTerm = RealTerm(z3, z3.ctx.mkReal("${literal.num}/${literal.den}"))
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun of(literal: Double): RealTerm = TODO()
    @Deprecated(NO_DOUBLE, level = DeprecationLevel.ERROR) fun of(literal: Float): RealTerm = TODO()
}

/**
 * A bit-vector sort and its signedness. [toBig] and [fromBig] convert between [V] and the number a value stands for,
 * which is negative for a negative value of a signed sort.
 */
class BvVars<V : Any> internal constructor(
    z3: Z3,
    val width: Int,
    val signed: Boolean,
    private val toBig: (V) -> BigInteger,
    private val fromBig: (BigInteger) -> V,
) : Vars<BvTerm<V>>(z3) {
    override val raw: BitVecSort = z3.ctx.mkBitVecSort(width)

    private val modulus = BigInteger.ONE.shiftLeft(width)   // 2^width
    private val min = if (signed) -modulus.shiftRight(1) else BigInteger.ZERO
    private val max = min + modulus - BigInteger.ONE

    /** For messages: "12 signed bits". */
    internal val description: String get() = "$width ${if (signed) "signed" else "unsigned"} bits"

    override fun wrap(rawExpr: Expr<*>): BvTerm<V> = BvTerm(this, typed(rawExpr))

    fun of(literal: V): BvTerm<V> = numeral(toBig(literal))

    /** For width-generic helpers: any Kotlin integer, range-checked when the line runs. */
    fun lit(number: Number): BvTerm<V> {
        val value = when (number) {
            is Byte, is Short, is Int, is Long -> BigInteger.valueOf(number.toLong())
            is BigInteger -> number
            is BigDecimal -> if (number.remainder(BigDecimal.ONE).signum() == 0) number.toBigIntegerExact() else null
            else -> null   // a Double or Float is not exact; any other Number has no known exact value
        }
        require(value != null) {
            "$number (${number::class.simpleName}) is not an exact whole number, so it cannot be a bit-vector literal. " +
                "Use a Byte, Short, Int, Long, BigInteger, or a BigDecimal without a fractional part."
        }
        return numeral(value)
    }

    /** The one place where a number becomes a numeral of this sort: in range, or IllegalArgumentException. Never wraps. */
    private fun numeral(value: BigInteger): BvTerm<V> {
        require(value in min..max) { "$value does not fit in $description, which hold $min..$max." }
        return BvTerm(this, z3.ctx.mkBV(value.mod(modulus).toString(), width))   // Z3 takes the unsigned value
    }

    /** The Kotlin value of [numeral], a model's value for a term of this sort. */
    internal fun valueOf(numeral: Expr<*>): V {
        val unsigned = (numeral as? BitVecNum)?.bigInteger   // never getLong(): it throws when the top bit is set
            ?: throw ArithmeticException("The term did not evaluate to a bit-vector numeral: Z3 returned $numeral.")
        return fromBig(if (unsigned > max) unsigned - modulus else unsigned)   // above max only when signed and the top bit is set
    }
}

class EnumVars<E : Enum<E>> internal constructor(z3: Z3, private val type: Class<E>) : Vars<EnumTerm<E>>(z3) {
    // Named after the class, not its simple name: two enum classes may share a simple name, and Z3 takes a sort name once.
    override val raw: EnumSort<E> = z3.ctx.mkEnumSort(type.name, *type.enumConstants.map { it.name }.toTypedArray())
    override fun wrap(rawExpr: Expr<*>): EnumTerm<E> = EnumTerm(this, typed(rawExpr))
    fun of(literal: E): EnumTerm<E> = EnumTerm(this, raw.getConst(literal.ordinal))

    /** The Kotlin value of [constant], a model's value for a term of this sort. */
    internal fun valueOf(constant: Expr<*>): E =
        type.enumConstants.getOrNull(raw.consts.indexOf(constant))
            ?: throw ArithmeticException("The term did not evaluate to a constant of ${type.name}: Z3 returned $constant.")
}

class AnyVars<S : Sort> internal constructor(z3: Z3, override val raw: S) : Vars<AnyTerm<S>>(z3) {
    override fun wrap(rawExpr: Expr<*>): AnyTerm<S> = AnyTerm(this, typed(rawExpr))
}

/** The function symbol [name] from [domain] to [result]'s sort. Its name is entered in the registry like a variable's. */
private fun Z3.funcDecl(name: String, domain: Array<Sort>, result: Vars<*>): FuncDecl<*> {
    declare(name)
    return ctx.mkFuncDecl(name, domain, result.raw)
}

/** What `function(a, result)` returns: declares a function symbol by name or by `by`. */
class FunVars1<A : Term<*>, R : Term<*>> internal constructor(private val z3: Z3, private val a: Vars<A>, private val result: Vars<R>) {
    operator fun invoke(name: String): Fun1<A, R> = Fun1(z3.funcDecl(name, arrayOf(a.raw), result), a, result)
    operator fun provideDelegate(thisRef: Any?, property: KProperty<*>): ReadOnlyProperty<Any?, Fun1<A, R>> {
        val function = invoke(property.name)   // declared once, here, not on every read of the property
        return ReadOnlyProperty { _, _ -> function }
    }
}

class FunVars2<A : Term<*>, B : Term<*>, R : Term<*>> internal constructor(
    private val z3: Z3, private val a: Vars<A>, private val b: Vars<B>, private val result: Vars<R>,
) {
    operator fun invoke(name: String): Fun2<A, B, R> = Fun2(z3.funcDecl(name, arrayOf(a.raw, b.raw), result), a, b, result)
    operator fun provideDelegate(thisRef: Any?, property: KProperty<*>): ReadOnlyProperty<Any?, Fun2<A, B, R>> {
        val function = invoke(property.name)
        return ReadOnlyProperty { _, _ -> function }
    }
}

/**
 * An uninterpreted function of one argument: `f(x)` is typed. An argument goes through its sort object's check
 * first: the compiler cannot tell sbits from ubits.
 */
class Fun1<A : Term<*>, R : Term<*>> internal constructor(val raw: FuncDecl<*>, private val aSort: Vars<A>, private val result: Vars<R>) {
    operator fun invoke(a: A): R = result.wrap(raw.apply(aSort.argument(a)))
}

class Fun2<A : Term<*>, B : Term<*>, R : Term<*>> internal constructor(
    val raw: FuncDecl<*>, private val aSort: Vars<A>, private val bSort: Vars<B>, private val result: Vars<R>,
) {
    operator fun invoke(a: A, b: B): R = result.wrap(raw.apply(aSort.argument(a), bSort.argument(b)))
}

/** `val stay by named { name -> SymVisit(int("${name}_day"), bool("${name}_overnight")) }`: a `by` delegate for your own class of terms. */
fun <T> named(make: (name: String) -> T): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, T>> =
    PropertyDelegateProvider { _, property ->
        val value = make(property.name)   // made once, here, not on every read of the property
        ReadOnlyProperty { _, _ -> value }
    }
