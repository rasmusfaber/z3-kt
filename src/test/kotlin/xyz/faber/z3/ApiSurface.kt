// One use of every public operation. These functions are compiled and never called: they pin the declarations
// (names, operand types, result types). MustNotCompileTest also compiles this file as a consumer would, so nothing
// here may rely on an internal declaration.
@file:Suppress("UNCHECKED_CAST", "unused")

package xyz.faber.z3

import com.microsoft.z3.BitVecSort
import com.microsoft.z3.BoolSort
import com.microsoft.z3.CharSort
import com.microsoft.z3.Context
import com.microsoft.z3.Expr
import com.microsoft.z3.FuncDecl
import com.microsoft.z3.IntSort
import com.microsoft.z3.Model
import com.microsoft.z3.Optimize
import com.microsoft.z3.RealSort
import com.microsoft.z3.SeqSort
import com.microsoft.z3.Solver
import com.microsoft.z3.Sort
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.time.Duration.Companion.seconds

enum class Colour { RED, GREEN, BLUE }

data class Visit(val day: Int, val overnight: Boolean)

/** A structured variable: a class of terms of two sorts, which reads back as a [Visit] and builds a constraint of its own. */
@MustUseReturnValues
class SymVisit(val day: IntTerm, val overnight: BoolTerm) : Symbolic<Visit> {
    override fun read(model: Z3Model) = Visit(model.int(day), model[overnight])
    infix fun endsBefore(other: SymVisit): BoolTerm = day + overnight.toInt() lt other.day
}

// ---- scope and lifetime

fun scopeBlock(): Int = z3 { ctx.hashCode() }

fun scopeEarlyReturn(bail: Boolean): Int? = z3 {
    val x by int
    if (bail) return null
    solver().solve().modelOrThrow().int(x)
}

fun scopeLongerLife(): Boolean = Z3().use { z -> z.solver().solve() is Sat }

fun scopeOwnContext(context: Context): Z3 = Z3(context)

// ---- declaring variables

fun declaring(i: Int, n: Int, rows: Int, cols: Int) = z3 {
    val x by int
    val t = int("t$i")
    val tmp = int.fresh("tmp")
    val anonymous = int.fresh()
    val counts = int.list("b", n)
    val cells: List<List<IntTerm>> = int.grid("c", rows, cols)
    val stay by named { name -> SymVisit(int("${name}_day"), bool("${name}_overnight")) }
    val visit: SymVisit = stay
    val inOrder: BoolTerm = stay endsBefore visit
    val ints: List<IntTerm> = listOf(x, t, tmp, anonymous) + counts + cells.flatten()

    val flag: BoolTerm by bool
    val ratio: RealTerm by real
    val a: BvTerm<Byte> by int8
    val b: BvTerm<Short> by int16
    val c: BvTerm<Int> by int32
    val d: BvTerm<Long> by int64
    val e: BvTerm<UByte> by uint8
    val f: BvTerm<UShort> by uint16
    val g: BvTerm<UInt> by uint32
    val h: BvTerm<ULong> by uint64
    val s: BvTerm<BigInteger> = sbits(12)("s")
    val u: BvTerm<BigInteger> = ubits(12)("u")
    listOf(visit, inOrder, ints, flag, ratio, a, b, c, d, e, f, g, h, s, u)
}

fun sortObjects(z: Z3): List<Any> {
    val vars: List<Vars<*>> = listOf(z.bool, z.int, z.real, z.int8, z.uint64, z.sbits(5), z.enumOf<Colour>(), z.array(z.int, z.bool))
    val rawSorts: List<Sort> = vars.map { it.raw }
    val typedSorts: Triple<BoolSort, IntSort, RealSort> = Triple(z.bool.raw, z.int.raw, z.real.raw)
    val bvSort: BitVecSort = z.int64.raw
    val shape: List<Any> = listOf(z.int64.width, z.int64.signed, z.int.z3)
    return vars + rawSorts + typedSorts + bvSort + shape
}

fun literals() = z3 {
    val leaves: List<Term<*>> = listOf(
        bool.of(true), int.of(5), int.of(5L), int.of(BigInteger.TEN),
        real.of(1), real.of(BigDecimal("0.1")), real.of(Rational(BigInteger.ONE, BigInteger.TWO)),
        real.of(Rational(1, 2)), real.of(Rational(3)), real.of(Rational(BigInteger.TEN)),
        int8.of(3), int16.of(3), int32.of(3), int64.of(3), int8.of(-128), int64.of(Long.MIN_VALUE),
        uint8.of(3u), uint16.of(3u), uint32.of(3u), uint64.of(3u), uint8.of(255u), uint64.of(ULong.MAX_VALUE),
        sbits(12).of(BigInteger.TWO), ubits(12).of(BigInteger.TWO),
        int8.lit(3), uint8.lit(3), int64.lit(3L), uint64.lit(BigInteger.ONE.shl(63)), sbits(12).lit(3), ubits(12).lit(3),
        enumOf<Colour>().of(Colour.RED),
    )
    leaves
}

// ---- booleans

fun boolOps(a: BoolTerm, b: BoolTerm, c: BoolTerm): List<Term<*>> {
    val connectives: List<BoolTerm> = listOf(!a, a and b, a and b and c, !(a and b), a.implies(b), a.iff(b), a.xor(b))
    val asInt: IntTerm = a.toInt()
    return connectives + asInt
}

// ---- integers and reals

fun intOps(x: IntTerm, y: IntTerm): List<Term<*>> {
    val arithmetic: List<IntTerm> = listOf(
        x + y, x - y, x * y, -x,
        x + 1, x - 1, x * 2, x + 1L, x + BigInteger.TEN,
        1 + x, 1 - x, 2 * x, 3L * x, BigInteger.TEN + x,
        x.ediv(y), x.emod(y), x.tdiv(y), x.trem(y), x.ediv(2), x.emod(10), x.tdiv(2), x.trem(2),
        x.emod(10) + 3,
    )
    val comparisons: List<BoolTerm> = listOf(
        x eq y, x neq y, x lt y, x le y, x gt y, x ge y,
        x eq 1, x neq 1, x lt 1, x le 1, x gt 1, x ge 1L,
        x inRange 1..9, x inRange 1L..9L, x inRange 1..<10,
        x + 1 eq 2 * y,
    )
    val asReal: RealTerm = x.toReal()
    return arithmetic + comparisons + asReal
}

fun realOps(r: RealTerm, q: RealTerm, x: IntTerm): List<Term<*>> {
    val arithmetic: List<RealTerm> = listOf(
        r + q, r - q, r * q, r / q, -r,
        r + 1, r - 1, r * 2, r / 3, r + BigDecimal("0.5"),
        1 + r, 1 - r, 2 * r, 1 / r, BigDecimal("0.5") * r,
        r + x.toReal(),
    )
    val comparisons: List<BoolTerm> = listOf(
        r eq q, r neq q, r lt q, r le q, r gt q, r ge q,
        r eq 1, r neq 1, r lt 1, r le 1, r gt 1, r ge 1,
        r inRange 1..9,
    )
    val floor: IntTerm = r.floor()
    return arithmetic + comparisons + floor
}

// ---- vectors of Int or Real terms

fun vectors(m: Z3Model) = z3 {
    val p: IntVec = int.vec("p", 3)
    val q: RealVec = real.vec("q", 2)
    val origin: RealVec by named { real.vec(it, 2) }
    val fromList: TermVec<IntTerm, BigInteger> = TermVec(int.list("xs", 3))
    val constants: Pair<IntVec, RealVec> = int.vecOf(1, 2L, BigInteger.TEN) to real.vecOf(1, BigDecimal("0.5"))
    val t by int; val k by real
    val ints: List<IntVec> = listOf(p + fromList, p - fromList, -p, p * 2, p * BigInteger.TEN, 2 * p, 3L * p, p * t, t * p)
    val reals: List<RealVec> = listOf(q + origin, q - origin, -q, q * BigDecimal("0.5"), BigDecimal("0.5") * q, q * k, k * q)
    val comparisons: List<BoolTerm> = listOf(p eq fromList, p neq fromList, p * 2 eq constants.first, q neq constants.second)
    val coordinates: List<IntTerm> = p.terms + p[0]
    val size: Int = p.size
    val values: List<BigInteger> = m[p]
    val realValues: List<Rational> = q.read(m)
    val rows: List<List<BigInteger>> = m[listOf(p, fromList)]
    val whole: List<Int> = m.ints(p.terms)
    val total: IntTerm = p.terms.sum()
    val structural: Boolean = p == fromList
    listOf(ints, reals, comparisons, coordinates, size, values, realValues, rows, whole, total, structural, p.hashCode(), p.toString())
}

// A helper over vectors of either sort.
fun <T : ArithTerm<T, V>, V> evenlySpaced(a: TermVec<T, V>, b: TermVec<T, V>, c: TermVec<T, V>): BoolTerm = b * 2 eq a + c
fun <T : ArithTerm<T, V>, V> pairOf(sort: Vars<T>, name: String): TermVec<T, V> = sort.vec(name, 2)

// ---- bit-vectors

fun bvLiteralOperands() = z3 {
    val a8 by int8; val a16 by int16; val a32 by int32; val a64 by int64
    val u8 by uint8; val u16 by uint16; val u32 by uint32; val u64 by uint64
    val signed: List<Term<*>> = listOf(
        a8 + 3, a8 - 3, a8 * 3, a8 / 3, a8 % 3, a8 and 0x7F, a8 or 1, a8 xor 1, a8 + (-128),
        a16 + 3, a16 * 300, a32 + 3, a32 * 70_000, a64 + 3, a64 * 10, a64 and 0xFF, a64 + 5_000_000_000,
        a8 eq 1, a8 neq 1, a8 lt 1, a8 le 127, a8 gt -1, a8 ge -128, a16 le 200, a32 le 200, a64 ge Long.MIN_VALUE,
    )
    val unsigned: List<Term<*>> = listOf(
        u8 + 3u, u8 - 3u, u8 * 3u, u8 / 3u, u8 % 3u, u8 and 0xFFu, u8 or 1u, u8 xor 1u,
        u16 + 3u, u16 * 300u, u32 + 3u, u32 * 70_000u, u64 + 3u, u64 + 3uL, u64 and 0xFFFF_FFFF_FFFF_FFFFu,
        u8 eq 1u, u8 neq 1u, u8 lt 1u, u8 le 200u, u8 gt 0u, u8 ge 255u, u16 le 200u, u32 le 200u, u64 le ULong.MAX_VALUE,
    )
    signed + unsigned
}

fun bvOps(a: BvTerm<Byte>, b: BvTerm<Byte>, u: BvTerm<UByte>, v: BvTerm<UByte>, i: BvTerm<Int>, l: BvTerm<Long>): List<Term<*>> {
    val followSignedness: List<Term<*>> = listOf(
        a lt b, a le b, a gt b, a ge b, a / b, a % b, a shr 1, a shr b,
        u lt v, u le v, u gt v, u ge v, u / v, u % v, u shr 1, u shr v,
    )
    val sameForBoth: List<Term<*>> = listOf(
        a eq b, a neq b, a ushr 1, a ushr b, a shl 1, a shl b, a and b, a or b, a xor b, a.inv(), -a, a + b, a - b, a * b,
        u eq v, u neq v, u ushr 1, u ushr v, u shl 1, u shl v, u and v, u or v, u xor v, u.inv(), -u, u + v, u - v, u * v,
        i shl 3, i shr 3, i ushr 3, i + 3,   // int32: V is Int, the same type as a constant shift count
    )
    val chain: BvTerm<Long> = l and 0xFF or l xor l shl 2 shr 1   // one precedence, left to right, as on Long
    val masked: BoolTerm = l and 0xFF eq 0
    return followSignedness + sameForBoth + chain + masked
}

fun bvConversions() = z3 {
    val a8 by int8; val a16 by int16; val a32 by int32; val a64 by int64
    val u8 by uint8; val u16 by uint16; val u32 by uint32; val u64 by uint64
    val sb = sbits(12)("sb"); val ub = ubits(12)("ub")

    val t1: BvTerm<UByte> = a8.toUnsigned(); val t2: BvTerm<UShort> = a16.toUnsigned()
    val t3: BvTerm<UInt> = a32.toUnsigned(); val t4: BvTerm<ULong> = a64.toUnsigned()
    val t5: BvTerm<Byte> = u8.toSigned(); val t6: BvTerm<Short> = u16.toSigned()
    val t7: BvTerm<Int> = u32.toSigned(); val t8: BvTerm<Long> = u64.toSigned()
    val t9: BvTerm<BigInteger> = sb.toUnsigned(); val t10: BvTerm<BigInteger> = ub.toSigned()

    val x1: BvTerm<BigInteger> = a64.extract(7, 0)
    val x2: BvTerm<BigInteger> = a8.concat(u8)
    val x3: BvTerm<BigInteger> = u8.zeroExtend(8)
    val x4: BvTerm<BigInteger> = a8.signExtend(56)
    val c1: BvTerm<Byte> = a64.extract(7, 0).convertTo(int8)
    val c2: BvTerm<Long> = a8.signExtend(56).convertTo(int64)
    val c3: BvTerm<UShort> = a8.concat(u8).convertTo(uint16)
    val c4: BvTerm<BigInteger> = a8.convertTo(sbits(8))

    // sbits/ubits: a literal is a BigInteger or any Kotlin integer
    val wide: List<Term<*>> = listOf(
        sb + BigInteger.ONE, sb + 3, sb - 3, sb * 3L, ub / 3, ub % 3, sb and 0xFF, sb or 1, sb xor 1,
        sb eq 3, sb neq 3, sb lt 3, sb le 3, ub gt 3, ub ge 3, sb le BigInteger.TEN,
        sb + sb.sort.lit(3), sb shl 2, ub ushr 2, sb shr 1, sb.inv(), -sb, sb lt sb, ub / ub,
    )
    listOf(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, x1, x2, x3, x4, c1, c2, c3, c4) + wide
}

fun <V : Any> isOdd(x: BvTerm<V>): BoolTerm = x and x.sort.lit(1) eq x.sort.lit(1)   // a width-generic helper

// ---- arrays, functions, quantifiers, enums

fun theories() = z3 {
    val x by int; val y by int
    val mem: ArrayTerm<IntTerm, IntTerm> by array(int, int)
    val nested by array(int, array(int, bool))
    val read: IntTerm = mem[x]
    val deep: BoolTerm = nested[x][y]
    val stored: ArrayTerm<IntTerm, IntTerm> = mem.store(x, y)
    val arrays: List<BoolTerm> = listOf(mem eq stored, mem neq stored, stored[x] eq y)

    val f: Fun1<IntTerm, IntTerm> by function(int, int)
    val g: Fun2<IntTerm, RealTerm, BoolTerm> by function(int, real, bool)
    val h = function(int, int)("h")
    val k = function(int, int, int)("k")
    val applied: List<Term<*>> = listOf(f(x), g(x, y.toReal()), h(x), k(x, y))
    val declarations: List<FuncDecl<*>> = listOf(f.raw, g.raw)
    val quantified: List<BoolTerm> = listOf(
        forAll(int) { a -> f(a) gt a },
        forAll(int, real) { a, b -> g(a, b) and (h(a) eq a) },
        exists(int) { a -> f(a) eq 0 },
        exists(int, int) { a, b -> f(a) eq b },
    )

    val colour: EnumTerm<Colour> by enumOf<Colour>()
    val other = enumOf<Colour>().fresh("other")
    val enums: List<BoolTerm> = listOf(colour eq other, colour neq other, colour eq Colour.RED, colour neq Colour.BLUE)
    listOf(read, deep) + arrays + applied + declarations + quantified + enums
}

// ---- shared helpers

fun helpers() = z3 {
    val a by bool; val b by bool; val c by bool
    val x by int; val y by int; val r by real; val q by real
    val l by int64; val u by uint8; val w = sbits(12)("w")
    val colour by enumOf<Colour>()
    val branches: List<Term<*>> = listOf(
        ite(a, x, y), ite(a, x, 0), ite(a, 1, x),
        ite(a, r, q), ite(a, r, 0), ite(a, 1, r),
        ite(a, l, l), ite(a, l, 0), ite(a, 1, l), ite(a, u, 3u), ite(a, 3u, u),
        ite(a, w, w), ite(a, w, 3), ite(a, 3, w), ite(a, w, BigInteger.ONE), ite(a, BigInteger.ONE, w),
        ite(a, colour, Colour.GREEN), ite(a, Colour.GREEN, colour),
        ite(a, b, c),
    )
    val typedInt: IntTerm = ite(a, x, 0)
    val typedBv: BvTerm<Long> = ite(a, 1, l)
    val typedEnum: EnumTerm<Colour> = ite(a, colour, Colour.RED)
    val nary: List<BoolTerm> = listOf(
        allOf(a), allOf(a, b, c), allOf(listOf(a, b)), allOf(emptyList()),
        anyOf(a), anyOf(a, b, c), anyOf(listOf(a, b)), anyOf(emptyList()),
        distinct(x), distinct(x, y), distinct(listOf(x, y)), distinct(emptyList()),
        equal(x, y), equal(a, b),
        atMost(1, listOf(a, b, c)), atLeast(1, listOf(a, b, c)), exactly(1, listOf(a, b, c)),
    )
    val ints: List<IntTerm> = listOf(abs(x), min(x, y), max(x, y), listOf(x, y).sum(), emptyList<IntTerm>().sum(), countTrue(listOf(a, b)))
    val reals: List<RealTerm> = listOf(abs(r), min(r, q), max(r, q), listOf(r, q).sum(), emptyList<RealTerm>().sum())
    val stdlibStillWorks: Int = listOf(1, 2, 3).sum() + kotlin.math.abs(-3) + kotlin.math.max(1, 2)
    branches + typedInt + typedBv + typedEnum + nary + ints + reals + stdlibStillWorks
}

// A helper that only combines terms is an ordinary function; one that folds a collection takes the Z3 as its receiver.
fun manhattan(ax: IntTerm, ay: IntTerm, bx: IntTerm, by: IntTerm): IntTerm = abs(ax - bx) + abs(ay - by)
fun clamp(x: IntTerm, lo: Int, hi: Int): IntTerm = ite(x lt lo, lo, ite(x gt hi, hi, x))
fun <T : Term<*>> pick(c: BoolTerm, a: T, b: T): T = ite(c, a, b)
fun <T : Term<*>> same(a: T, b: T): BoolTerm = equal(a, b)
fun Z3.total(xs: List<IntTerm>): IntTerm = xs.sum()

// ---- terms as values

fun termsAsValues(x: IntTerm, y: IntTerm): List<Any> {
    val structural: Boolean = x == y
    val keyed: Map<IntTerm, Int> = mapOf(x to 1, y to 2)
    val unique: Set<Term<*>> = setOf(x, y)
    val smtLib: String = x.toString()
    return listOf(structural, keyed, unique, smtLib, x.hashCode(), x.z3)
}

// ---- everything else in Z3: raw out, wrap in

fun escapeHatch() = z3 {
    val x by int; val p by bool; val l by int64
    val s = solver()
    val rawTerms: Triple<Expr<IntSort>, Expr<BoolSort>, Expr<BitVecSort>> = Triple(x.raw, p.raw, l.raw)
    val rawEngines: Pair<Solver, Optimize> = s.raw to optimizer().raw
    val wrapped: IntTerm = int.wrap(ctx.mkAdd(x.raw, ctx.mkInt(1)))
    val wrappedBool: BoolTerm = bool.wrap(ctx.mkTrue())
    val wrappedBv: BvTerm<Long> = int64.wrap(ctx.mkBV(1, 64))
    val rewrapped: Term<BigInteger> = x.wrap(x.raw)

    val strings: AnyVars<SeqSort<CharSort>> = sortOf(ctx.stringSort)
    val name: AnyTerm<SeqSort<CharSort>> = strings("name")
    val hello: AnyTerm<SeqSort<CharSort>> = strings.wrap(ctx.mkString("hello"))
    s.add(name eq hello, name neq hello)
    s.addRaw(ctx.mkPrefixOf(hello.raw, name.raw))

    val adopted = Z3Solver(this, ctx.mkSolver(ctx.mkTactic("qfnra-nlsat")))
    val adoptedOptimizer = Z3Optimizer(this, ctx.mkOptimize())
    val model = adopted.solve().modelOrThrow()
    val rawModel: Model = model.raw
    val read: Expr<SeqSort<CharSort>> = model[name]
    listOf(rawTerms, rawEngines, wrapped, wrappedBool, wrappedBv, rewrapped, adoptedOptimizer, rawModel, read, model.z3)
}

/** The hierarchy is open: a term class and a sort object for a theory the library lacks. */
class StringTerm(z3: Z3, override val raw: Expr<SeqSort<CharSort>>) : Term<String>(z3) {
    override fun wrap(raw: Expr<*>) = StringTerm(z3, raw as Expr<SeqSort<CharSort>>)
    override fun read(model: Z3Model): String = model.raw.eval(raw, true).string
}

class StringVars(z3: Z3) : Vars<StringTerm>(z3) {
    override val raw: SeqSort<CharSort> get() = z3.ctx.stringSort
    override fun wrap(rawExpr: Expr<*>) = StringTerm(z3, rawExpr as Expr<SeqSort<CharSort>>)
}

fun ownTermClass(c: BoolTerm, m: Z3Model) = z3 {
    val string = StringVars(this)
    val first by string
    val second = string.fresh()
    val picked: StringTerm = ite(c, first, second)
    val value: String = m[picked]
    listOf(picked, value, equal(first, second), distinct(first, second))
}

// ---- engines

fun rules(engine: Engine, x: IntTerm) = engine.add(x ge 0)   // feeds a solver or an optimizer

fun engineMembers(z: Z3, x: IntTerm, y: IntTerm, p: BoolTerm): List<Any> {
    val results = mutableListOf<Any>()
    for (engine in listOf<Engine>(z.solver(), z.optimizer())) {
        rules(engine, x)
        engine.add(x gt 0)
        engine.add(x gt 0, y gt 0)
        engine.add(listOf(x gt 0, y gt 0))
        engine.add("x is small", x lt 5)
        engine.addRaw(p.raw)
        engine.configure("timeout" to 1000, "random_seed" to 7)
        val inside: Int = engine.scoped { engine.add(x gt 3); 1 }
        engine.scoped { engine.add(x gt 3) }
        results += inside
        results += engine.z3
    }
    return results
}

fun solverMembers(s: Z3Solver, x: IntTerm, y: IntTerm, p: BoolTerm, r: RealTerm, b: BvTerm<Byte>): List<Any> {
    val outcomes: List<Outcome> = listOf(s.solve(), s.solve(p), s.solve(p, x gt 0, timeout = 5.seconds), s.solve(timeout = 5.seconds))
    val unique: List<UniqueOutcome> = listOf(s.solveUnique(x), s.solveUnique(x + y), s.solveUnique(x, y, p, r, b, timeout = 5.seconds))
    val models: List<Z3Model> = s.solutions(x, y, limit = 10) + s.solutions(x, limit = 10, timeout = 5.seconds)
    val incomplete: List<Z3Model> = try {
        s.solutions(x, limit = 3)
    } catch (e: IncompleteEnumerationException) {
        println(e.reason)
        e.found
    }
    return outcomes + unique + models + incomplete
}

fun uniqueInVectorsAndLists(s: Z3Solver, v: IntVec, w: RealVec, xs: List<IntTerm>, flags: Set<BoolTerm>, t: IntTerm): List<Any> {
    val unique: List<UniqueOutcome> = listOf(
        s.solveUnique(v), s.solveUnique(v, w), s.solveUnique(v, w, v, timeout = 5.seconds),
        s.solveUnique(xs), s.solveUnique(xs, flags), s.solveUnique(xs, flags, xs, timeout = 5.seconds),
        s.solveUnique(v.terms + t),   // a vector together with a single term
    )
    val models: List<Z3Model> = s.solutions(v, limit = 10) + s.solutions(v, w, limit = 10, timeout = 5.seconds) +
        s.solutions(xs, limit = 10) + s.solutions(xs, flags, limit = 10, timeout = 5.seconds)
    return unique + models
}

fun optimizerMembers(o: Z3Optimizer, x: IntTerm, r: RealTerm, b: BvTerm<Byte>, u: BvTerm<BigInteger>, p: BoolTerm): List<OptOutcome> {
    o.minimize(x); o.minimize(r); o.minimize(b); o.minimize(u)
    o.maximize(x); o.maximize(r); o.maximize(b); o.maximize(u)
    o.minimize(t = x); o.maximize(t = x)   // the parameter is called t
    o.soft(p); o.soft(p, 3); o.soft(p, weight = 2, group = "g")
    return listOf(o.solve(), o.solve(p, timeout = 5.seconds))
}

// ---- outcomes: every kind in an else-free when

fun describe(o: Outcome): String = when (o) {
    is Sat -> "sat ${o.model}"
    is Unsat -> "unsat ${o.core} ${o.coreIsPartial}"
    is Unknown -> "unknown ${o.reason}"
}

fun describe(o: OptOutcome): String = when (o) {
    is Sat -> "sat ${o.model}"
    is Unsat -> "unsat ${o.core} ${o.coreIsPartial}"
    is Unknown -> "unknown ${o.reason}"
    is Unbounded -> "unbounded ${o.objective} ${o.model}"
    is NotAttained -> "approaches ${o.limit} (${o.exactLimit?.num}/${o.exactLimit?.den}) for ${o.objective} ${o.model}"
}

fun describeNested(o: OptOutcome): String = when (o) {
    is Outcome -> describe(o)
    is Unbounded, is NotAttained -> "no optimum"
}

fun describe(o: UniqueOutcome): String = when (o) {
    is Unique -> "unique ${o.model}"
    is Ambiguous -> "ambiguous ${o.first} ${o.second}"
    is Undecided -> "undecided ${o.model} ${o.reason}"
    is Unsat -> "unsat ${o.core} ${o.coreIsPartial}"
    is Unknown -> "unknown ${o.reason}"
}

fun describeAsStatements(o: Outcome, p: OptOutcome, u: UniqueOutcome) {
    when (o) { is Sat -> println("s"); is Unsat -> println("u"); is Unknown -> println("?") }
    when (p) { is Sat -> println("s"); is Unsat -> println("u"); is Unknown -> println("?"); is Unbounded -> println("oo"); is NotAttained -> println("eps") }
    when (u) { is Unique -> println("1"); is Ambiguous -> println("2"); is Undecided -> println("1?"); is Unsat -> println("u"); is Unknown -> println("?") }
}

fun modelsOf(o: Outcome, p: OptOutcome): List<Any?> {
    val refused: OptOutcome? = try {
        println(o.modelOrThrow())
        null
    } catch (e: NoModelException) {
        e.outcome
    }
    return listOf(refused, o.modelOrThrow(), o.modelOrNull(), p.modelOrThrow(), p.modelOrNull())
}

fun modelOf(u: UniqueOutcome): Z3Model? = try {
    u.modelOrThrow()
} catch (e: NotUniqueException) {
    val notUnique: UniqueOutcome = e.outcome
    println("$notUnique: ${e.message}")
    null
} catch (e: NoModelException) {
    null
}

fun notUnique(u: UniqueOutcome): IllegalStateException = NotUniqueException(u, "not unique")

// ---- reading values

fun modelReads(m: Z3Model) = z3 {
    val x by int; val r by real; val p by bool
    val b by int8; val u by uint64; val w = sbits(12)("w")
    val colour by enumOf<Colour>()
    val mem by array(int, int)
    val xs = int.list("xs", 3); val grid = int.grid("g", 2, 2)
    val visit = SymVisit(int("day"), bool("overnight"))

    val vx: BigInteger = m[x]
    val vr: Rational = m[r]
    val vp: Boolean = m[p]
    val vb: Byte = m[b]
    val vu: ULong = m[u]
    val vw: BigInteger = m[w]
    val vc: Colour = m[colour]
    val vmem: Expr<*> = m[mem]
    val velement: BigInteger = m[mem[x]]
    val vxs: List<BigInteger> = m[xs]
    val vvisit: Visit = m[visit]
    val vvisits: List<Visit> = m[listOf(visit, visit)]
    val vsum: BigInteger = m[x + 1]
    val vgrid: List<List<BigInteger>> = grid.map { m[it] }

    val i: Int = m.int(x)
    val l: Long = m.long(x)
    val iw: Int = m.int(w)
    val ii: List<Int> = m.ints(xs)
    val ll: List<Long> = m.longs(xs)
    val d: Double = m.double(r)
    val rational: List<Any> = listOf(vr.num, vr.den, vr.toIntExact(), vr.toLongExact(), vr.toDouble())

    val rs = real.list("rs", 3)   // a real term as a whole number
    val ri: Int = m.int(r)
    val rl: Long = m.long(r)
    val rii: List<Int> = m.ints(rs)
    val rll: List<Long> = m.longs(rs)
    listOf(vx, vr, vp, vb, vu, vw, vc, vmem, velement, vxs, vvisit, vvisits, vsum, vgrid, i, l, iw, ii, ll, d, rational, ri, rl, rii, rll)
}
