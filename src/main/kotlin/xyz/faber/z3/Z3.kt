@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.Context
import com.microsoft.z3.Expr
import com.microsoft.z3.Sort
import java.math.BigInteger
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract

/** Opens a Z3 context, runs [block], closes the context. Read results inside the block. */
@OptIn(ExperimentalContracts::class)
inline fun <R> z3(block: Z3.() -> R): R {
    contract {
        callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        returnsResultOf(block)   // the unused-return-value checker looks at the block's last expression, as it does for `run`
    }
    return Z3().use(block)
}

/**
 * One Z3 context and the only source of leaves: variables, literals and n-ary helpers over collections that may be
 * empty. Used by one thread at a time. [ctx] is the raw escape hatch.
 */
class Z3(val ctx: Context = Context()) : AutoCloseable {
    private val names = HashSet<String>()
    private val enums = HashMap<Class<*>, EnumVars<*>>()   // Z3 throws when an enumeration sort is created twice

    /** Enters a variable or function name in the registry: a name is declared once in a [Z3], whatever its sort. */
    internal fun declare(name: String) {
        require(names.add(name)) {
            "\"$name\" is already declared in this Z3, and a name is declared once. " +
                "To use the same variable again, keep what the first declaration returned (for names that come from data, " +
                "see \"Variables by name\" in the README). " +
                "For a new variable on each pass of a loop or each call of a helper, use fresh()."
        }
    }

    /** Every engine and model entry point calls this before any raw call: raw Z3 can crash the JVM on a foreign term. */
    internal fun own(t: Term<*>) {
        // The message does not show the term: its toString is a raw call, which throws when the term's Z3 is closed.
        require(t.z3 === this) { "The term belongs to another Z3: a term is used with the engines and models of the Z3 that made it." }
    }

    override fun close(): Unit = ctx.close()

    val bool: BoolVars = BoolVars(this)
    val int: IntVars = IntVars(this)
    val real: RealVars = RealVars(this)
    val int8: BvVars<Byte> = BvVars(this, 8, true, { BigInteger.valueOf(it.toLong()) }, BigInteger::byteValueExact)
    val int16: BvVars<Short> = BvVars(this, 16, true, { BigInteger.valueOf(it.toLong()) }, BigInteger::shortValueExact)
    val int32: BvVars<Int> = BvVars(this, 32, true, { BigInteger.valueOf(it.toLong()) }, BigInteger::intValueExact)
    val int64: BvVars<Long> = BvVars(this, 64, true, BigInteger::valueOf, BigInteger::longValueExact)
    val uint8: BvVars<UByte> = BvVars(this, 8, false, { BigInteger.valueOf(it.toLong()) }, { it.toInt().toUByte() })
    val uint16: BvVars<UShort> = BvVars(this, 16, false, { BigInteger.valueOf(it.toLong()) }, { it.toInt().toUShort() })
    val uint32: BvVars<UInt> = BvVars(this, 32, false, { BigInteger.valueOf(it.toLong()) }, { it.toLong().toUInt() })
    val uint64: BvVars<ULong> = BvVars(this, 64, false, { BigInteger(it.toString()) }, { it.toLong().toULong() })

    /** A signed bit-vector sort of any width. */
    fun sbits(width: Int): BvVars<BigInteger> = BvVars(this, width, true, { it }, { it })

    /** An unsigned bit-vector sort of any width. */
    fun ubits(width: Int): BvVars<BigInteger> = BvVars(this, width, false, { it }, { it })

    fun <I : Term<*>, E : Term<*>> array(index: Vars<I>, element: Vars<E>): Vars<ArrayTerm<I, E>> =
        object : Vars<ArrayTerm<I, E>>(this@Z3) {
            override val raw: Sort = ctx.mkArraySort(index.raw, element.raw)
            override fun wrap(rawExpr: Expr<*>): ArrayTerm<I, E> = ArrayTerm(this, index, element, typed<Sort>(rawExpr))
        }

    fun <A : Term<*>, R : Term<*>> function(a: Vars<A>, result: Vars<R>): FunVars1<A, R> = FunVars1(this, a, result)
    fun <A : Term<*>, B : Term<*>, R : Term<*>> function(a: Vars<A>, b: Vars<B>, result: Vars<R>): FunVars2<A, B, R> =
        FunVars2(this, a, b, result)

    /**
     * The variable a quantifier binds: a fresh constant of [sort]. Raw Z3 checks the context of a quantifier's body
     * but not of its bound constants, so a sort object of another [Z3] is rejected here.
     */
    private fun <A : Term<*>> bound(sort: Vars<A>): A {
        require(sort.z3 === this) { "The sort object belongs to another Z3: forAll and exists take sort objects of the Z3 they are called on." }
        return sort.fresh("q")
    }

    /** [body] quantified over [variables], the bound variables it was built with. */
    private fun quantified(universal: Boolean, body: BoolTerm, vararg variables: Term<*>): BoolTerm =
        BoolTerm(this, ctx.mkQuantifier(universal, variables.map { it.raw }.toTypedArray(), body.raw, 1, null, null, null, null))

    fun <A : Term<*>> forAll(a: Vars<A>, body: (A) -> BoolTerm): BoolTerm = bound(a).let { x -> quantified(true, body(x), x) }
    fun <A : Term<*>, B : Term<*>> forAll(a: Vars<A>, b: Vars<B>, body: (A, B) -> BoolTerm): BoolTerm {
        val x = bound(a); val y = bound(b)
        return quantified(true, body(x, y), x, y)
    }
    fun <A : Term<*>> exists(a: Vars<A>, body: (A) -> BoolTerm): BoolTerm = bound(a).let { x -> quantified(false, body(x), x) }
    fun <A : Term<*>, B : Term<*>> exists(a: Vars<A>, b: Vars<B>, body: (A, B) -> BoolTerm): BoolTerm {
        val x = bound(a); val y = bound(b)
        return quantified(false, body(x, y), x, y)
    }

    inline fun <reified E : Enum<E>> enumOf(): EnumVars<E> = enumOf(E::class.java)
    @PublishedApi internal fun <E : Enum<E>> enumOf(type: Class<E>): EnumVars<E> {
        @Suppress("UNCHECKED_CAST")   // the entry for a class is the sort object made from that class
        return enums.getOrPut(type) { EnumVars(this, type) } as EnumVars<E>
    }

    /** The sort object for a raw sort the library has no class for; its terms are [AnyTerm]s. */
    fun <S : Sort> sortOf(raw: S): AnyVars<S> = AnyVars(this, raw)

    // For collections that may be empty. The fixed-arity forms are top-level and need no Z3.
    // Z3 gives `and`, `or` and `distinct` without arguments their neutral values: true, false, true.
    fun allOf(constraints: Iterable<BoolTerm>): BoolTerm = BoolTerm(this, ctx.mkAnd(*constraints.map { it.raw }.toTypedArray()))
    fun anyOf(constraints: Iterable<BoolTerm>): BoolTerm = BoolTerm(this, ctx.mkOr(*constraints.map { it.raw }.toTypedArray()))

    /** The sorts of the terms are checked when the line runs. */
    fun distinct(terms: Iterable<Term<*>>): BoolTerm {
        val all = terms.toList()
        // Every pair is compared, so this takes n^2 sort lookups: about a second for 2000 terms. Checking each term
        // against the first term and against the first BvTerm would find the same mismatches in one pass, should
        // the quadratic cost ever show in a profile.
        for (i in all.indices) for (j in 0 until i) sameSort(all[j], all[i])
        return BoolTerm(this, ctx.mkDistinct(*all.map { it.raw }.toTypedArray()))
    }

    fun Iterable<IntTerm>.sum(): IntTerm {
        val raws = map { it.raw }
        return if (raws.isEmpty()) int.of(0) else IntTerm(this@Z3, ctx.mkAdd(*raws.toTypedArray()))   // mkAdd throws without arguments
    }

    @JvmName("sumReal") fun Iterable<RealTerm>.sum(): RealTerm {
        val raws = map { it.raw }
        return if (raws.isEmpty()) real.of(0) else RealTerm(this@Z3, ctx.mkAdd(*raws.toTypedArray()))
    }

    fun atMost(k: Int, bools: Iterable<BoolTerm>): BoolTerm = BoolTerm(this, ctx.mkAtMost(bools.map { it.raw }.toTypedArray(), k))
    fun atLeast(k: Int, bools: Iterable<BoolTerm>): BoolTerm = BoolTerm(this, ctx.mkAtLeast(bools.map { it.raw }.toTypedArray(), k))
    fun exactly(k: Int, bools: Iterable<BoolTerm>): BoolTerm = bools.toList().let { atMost(k, it) and atLeast(k, it) }
    fun countTrue(bools: Iterable<BoolTerm>): IntTerm = bools.map { it.toInt() }.sum()

    fun solver(): Z3Solver = Z3Solver(this)
    fun optimizer(): Z3Optimizer = Z3Optimizer(this)
}
