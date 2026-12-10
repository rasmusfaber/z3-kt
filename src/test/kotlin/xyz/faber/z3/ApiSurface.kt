// One use of every public operation, and one only. These functions are compiled and never called: they pin the
// declarations (names, operand types, result types). MustNotCompileTest also compiles this file as a consumer would,
// so nothing here may rely on an internal declaration.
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

fun scopeEarlyReturn(bail: Boolean): Int? = z3 {
    if (bail) return null
    ctx.hashCode()
}

fun scopeLongerLife(context: Context): Context = Z3(context).use { it.ctx }

// ---- declaring variables

fun declaring(i: Int, n: Int, rows: Int, cols: Int) = z3 {
    val x by int
    val t = int("t$i")
    val anonymous = int.fresh()
    val counts = int.list("b", n)
    val cells: List<List<IntTerm>> = int.grid("c", rows, cols)
    val ints: List<IntTerm> = listOf(x, t, anonymous) + counts
    val stay: SymVisit by named { name -> SymVisit(int("${name}_day"), bool("${name}_overnight")) }

    val flag: BoolTerm by bool; val ratio: RealTerm by real
    val a: BvTerm<Byte> by int8; val b: BvTerm<Short> by int16; val c: BvTerm<Int> by int32; val d: BvTerm<Long> by int64
    val e: BvTerm<UByte> by uint8; val f: BvTerm<UShort> by uint16; val g: BvTerm<UInt> by uint32; val h: BvTerm<ULong> by uint64
    val s: BvTerm<BigInteger> = sbits(12)("s"); val u: BvTerm<BigInteger> = ubits(12)("u")
}

fun sortObjects(z: Z3) {
    val any: Vars<*> = z.array(z.int, z.bool)
    val rawSort: Sort = any.raw
    val typedSorts: Triple<BoolSort, IntSort, RealSort> = Triple(z.bool.raw, z.int.raw, z.real.raw)
    val bvSort: BitVecSort = z.int64.raw
    val width: Int = z.int64.width; val signed: Boolean = z.int64.signed
    val owner: Z3 = any.z3
}

fun literals() = z3 {
    val truth: BoolTerm = bool.of(true)
    val five: IntTerm = int.of(5)
    val fractions: Pair<Rational, Rational> = Rational(1, 2) to Rational(BigInteger.ONE, BigInteger.TWO)
    val reals: List<RealTerm> = listOf(real.of(1), real.of(fractions.first))
    val byte: BvTerm<Byte> = int8.of(3)
    val red: EnumTerm<Colour> = enumOf<Colour>().of(Colour.RED)
}

// ---- booleans

fun boolOps(a: BoolTerm, b: BoolTerm) {
    val connectives: List<BoolTerm> = listOf(!a, a and b, a.implies(b), a.iff(b), a.xor(b))
    val asInt: IntTerm = a.toInt()
}

// ---- integers and reals

fun intOps(x: IntTerm, y: IntTerm) {
    val arithmetic: List<IntTerm> = listOf(
        x + y, x - y, x * y, -x, x + 1, x - 1, x * 2, 1 + x, 1 - x, 2 * x,
        x.ediv(y), x.emod(y), x.tdiv(y), x.trem(y), x.ediv(2), x.emod(10), x.tdiv(2), x.trem(2),
    )
    val comparisons: List<BoolTerm> = listOf(
        x eq y, x neq y, x lt y, x le y, x gt y, x ge y,
        x eq 1, x neq 1, x lt 1, x le 1, x gt 1, x ge 1, x inRange 1..9,
    )
    val asReal: RealTerm = x.toReal()
}

// What Int and Real terms share is declared once, on ArithTerm, and intOps has it. These are a Real term's own.
fun realOps(r: RealTerm, q: RealTerm) {
    val quotients: List<RealTerm> = listOf(r / q, r / 3, 1 / r)
    val floor: IntTerm = r.floor()
}

// ---- vectors of Int or Real terms

fun vectors(m: Z3Model) = z3 {
    val p: IntVec = int.vec("p", 3)
    val fromList: TermVec<IntTerm, BigInteger> = TermVec(int.list("xs", 3))
    val constants: Pair<IntVec, RealVec> = int.vecOf(1, 2, 3) to real.vecOf(1, 2)
    val t by int
    val ints: List<IntVec> = listOf(p + fromList, p - fromList, -p, p * 2, 2 * p, p * t, t * p)
    val comparisons: List<BoolTerm> = listOf(p eq fromList, p neq fromList)
    val coordinates: List<IntTerm> = p.terms + p[0]
    val size: Int = p.size
    val values: List<BigInteger> = m[p]
}

// ---- bit-vectors

// A literal operand has the Kotlin type of the sort; a constant shift count is an Int for every sort.
fun bvOps(a: BvTerm<Byte>, b: BvTerm<Byte>) {
    val terms: List<BvTerm<Byte>> = listOf(
        a + b, a - b, a * b, a / b, a % b, a and b, a or b, a xor b, a shl b, a shr b, a ushr b, -a, a.inv(),
        a + 3, a - 3, a * 3, a / 3, a % 3, a and 0x7F, a or 1, a xor 1, a shl 1, a shr 1, a ushr 1,
    )
    val comparisons: List<BoolTerm> = listOf(
        a eq b, a neq b, a lt b, a le b, a gt b, a ge b,
        a eq 1, a neq 1, a lt 1, a le 127, a gt -1, a ge -128,
    )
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

    val resized: List<BvTerm<BigInteger>> = listOf(a64.extract(7, 0), a8.concat(u8), u8.zeroExtend(8), a8.signExtend(56))
    val back: BvTerm<Byte> = resized[0].convertTo(int8)

    // sbits/ubits: a literal is any Kotlin integer
    val wide: List<BvTerm<BigInteger>> = listOf(sb + 3, sb - 3, sb * 3L, ub / 3, ub % 3, sb and 0xFF, sb or 1, sb xor 1)
    val wideComparisons: List<BoolTerm> = listOf(sb eq 3, sb neq 3, sb lt 3, sb le 3, ub gt 3, ub ge 3)
}

fun <V : Any> isOdd(x: BvTerm<V>): BoolTerm = x and x.sort.lit(1) eq x.sort.lit(1)   // a width-generic helper

// ---- arrays, functions, quantifiers, enums

fun theories() = z3 {
    val x by int; val y by int
    val mem: ArrayTerm<IntTerm, IntTerm> by array(int, int)
    val read: IntTerm = mem[x]
    val stored: ArrayTerm<IntTerm, IntTerm> = mem.store(x, y)
    val arrays: List<BoolTerm> = listOf(mem eq stored, mem neq stored)

    val f: Fun1<IntTerm, IntTerm> by function(int, int)
    val g: Fun2<IntTerm, RealTerm, BoolTerm> by function(int, real, bool)
    val h: Fun1<IntTerm, IntTerm> = function(int, int)("h")
    val k: Fun2<IntTerm, IntTerm, IntTerm> = function(int, int, int)("k")
    val applied: Pair<IntTerm, BoolTerm> = f(x) to g(x, y.toReal())
    val declarations: List<FuncDecl<*>> = listOf(f.raw, g.raw)
    val quantified: List<BoolTerm> = listOf(
        forAll(int) { a -> f(a) gt a }, forAll(int, real) { a, b -> g(a, b) },
        exists(int) { a -> f(a) eq 0 }, exists(int, int) { a, b -> f(a) eq b },
    )

    val colour: EnumTerm<Colour> by enumOf<Colour>()
    val enums: List<BoolTerm> = listOf(colour eq colour, colour neq colour, colour eq Colour.RED, colour neq Colour.BLUE)
}

// ---- shared helpers

fun helpers() = z3 {
    val a by bool; val b by bool
    val x by int; val y by int; val r by real
    val l by int64; val w = sbits(12)("w")
    val colour by enumOf<Colour>()
    // ite: two terms of one class, or a term and a literal on either side
    val ints: List<IntTerm> = listOf(ite(a, x, y), ite(a, x, 0), ite(a, 1, x))
    val longs: List<BvTerm<Long>> = listOf(ite(a, l, 0), ite(a, 1, l))
    val wide: List<BvTerm<BigInteger>> = listOf(ite(a, w, 3), ite(a, 3, w))
    val colours: List<EnumTerm<Colour>> = listOf(ite(a, colour, Colour.GREEN), ite(a, Colour.GREEN, colour))
    val nary: List<BoolTerm> = listOf(
        allOf(a, b), allOf(listOf(a, b)), anyOf(a, b), anyOf(listOf(a, b)), distinct(x, y), distinct(listOf(x, y)), equal(x, y),
        atMost(1, listOf(a, b)), atLeast(1, listOf(a, b)), exactly(1, listOf(a, b)),
    )
    val folded: List<IntTerm> = listOf(abs(x), min(x, y), max(x, y), countTrue(listOf(a, b)))
    val realSum: RealTerm = listOf(r, r).sum()
}

fun Z3.total(xs: List<IntTerm>): IntTerm = xs.sum()   // a helper that folds a collection takes the Z3 as its receiver

// ---- everything else in Z3: raw out, wrap in

fun escapeHatch(m: Z3Model) = z3 {
    val x by int; val p by bool; val l by int64
    val rawTerms: Triple<Expr<IntSort>, Expr<BoolSort>, Expr<BitVecSort>> = Triple(x.raw, p.raw, l.raw)
    val wrapped: IntTerm = int.wrap(ctx.mkAdd(x.raw, ctx.mkInt(1)))
    val wrappedBool: BoolTerm = bool.wrap(ctx.mkTrue())
    val wrappedBv: BvTerm<Long> = int64.wrap(ctx.mkBV(1, 64))
    val rewrapped: Term<BigInteger> = x.wrap(x.raw)
    val owner: Z3 = x.z3

    val strings: AnyVars<SeqSort<CharSort>> = sortOf(ctx.stringSort)
    val name: AnyTerm<SeqSort<CharSort>> = strings("name")
    val hello: AnyTerm<SeqSort<CharSort>> = strings.wrap(ctx.mkString("hello"))
    val equalities: List<BoolTerm> = listOf(name eq hello, name neq hello)

    val adopted: Z3Solver = Z3Solver(this, ctx.mkSolver(ctx.mkTactic("qfnra-nlsat")))
    val adoptedOptimizer: Z3Optimizer = Z3Optimizer(this, ctx.mkOptimize())
    adopted.addRaw(ctx.mkPrefixOf(hello.raw, name.raw))
    val rawEngines: Pair<Solver, Optimize> = adopted.raw to adoptedOptimizer.raw
    val rawModel: Model = m.raw
    val read: Expr<SeqSort<CharSort>> = m[name]
    val modelOwner: Z3 = m.z3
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

// ---- engines

fun engineMembers(z: Z3, p: BoolTerm, q: BoolTerm) {
    val engines: Pair<Z3Solver, Z3Optimizer> = z.solver() to z.optimizer()
    for (engine in listOf<Engine>(engines.first, engines.second)) {   // a function that takes an Engine can feed either
        engine.add(p, q)
        engine.add(listOf(p, q))
        engine.add("a label", p)
        engine.configure("timeout" to 1000)
        val inside: Int = engine.scoped { 1 }
        val owner: Z3 = engine.z3
    }
}

// solveUnique and solutions list terms, vectors or lists of terms.
fun solverMembers(s: Z3Solver, x: IntTerm, p: BoolTerm, v: IntVec, w: RealVec, xs: List<IntTerm>, flags: Set<BoolTerm>) {
    val outcome: Outcome = s.solve(p, timeout = 5.seconds)
    val unique: List<UniqueOutcome> = listOf(
        s.solveUnique(x, p, timeout = 5.seconds), s.solveUnique(v, w, timeout = 5.seconds), s.solveUnique(xs, flags, timeout = 5.seconds),
    )
    val models: List<Z3Model> = try {
        s.solutions(x, p, limit = 9, timeout = 5.seconds) + s.solutions(v, w, limit = 9, timeout = 5.seconds) +
            s.solutions(xs, flags, limit = 9, timeout = 5.seconds)
    } catch (e: IncompleteEnumerationException) {
        val reason: String = e.reason
        e.found
    }
}

fun optimizerMembers(o: Z3Optimizer, x: IntTerm, r: RealTerm, b: BvTerm<Byte>, p: BoolTerm) {
    o.minimize(x); o.minimize(r); o.minimize(b)
    o.maximize(x); o.maximize(r); o.maximize(b)
    o.soft(p, weight = 2, group = "g")
    val outcome: OptOutcome = o.solve(p, timeout = 5.seconds)
}

// ---- outcomes: every kind in an else-free when

fun describe(o: Outcome): String = when (o) {
    is Sat -> "sat ${o.model}"
    is Unsat -> "unsat ${o.core} ${o.coreIsPartial}"
    is Unknown -> "unknown ${o.reason}"
}

fun describe(o: OptOutcome): String = when (o) {
    is Outcome -> describe(o)   // what a solver answers, an optimizer may answer too
    is Unbounded -> "unbounded ${o.objective} ${o.model}"
    is NotAttained -> "approaches ${o.limit} (${o.exactLimit?.num}/${o.exactLimit?.den}) for ${o.objective} ${o.model}"
}

fun describe(o: UniqueOutcome): String = when (o) {
    is Unique -> "unique ${o.model}"
    is Ambiguous -> "ambiguous ${o.first} ${o.second}"
    is Undecided -> "undecided ${o.model} ${o.reason}"
    is Unsat, is Unknown -> "no solution known"
}

fun modelOf(p: OptOutcome): Z3Model? = try {
    p.modelOrNull() ?: p.modelOrThrow()
} catch (e: NoModelException) {
    val refused: OptOutcome = e.outcome
    null
}

fun modelOf(u: UniqueOutcome): Z3Model? = try {
    u.modelOrThrow()
} catch (e: NotUniqueException) {
    val notUnique: UniqueOutcome = e.outcome
    null
}

// ---- reading values

fun modelReads(m: Z3Model) = z3 {
    val x by int; val r by real; val p by bool; val b by int8
    val colour by enumOf<Colour>()
    val mem by array(int, int)
    val xs = int.list("xs", 3); val rs = real.list("rs", 3)
    val visit = SymVisit(int("day"), bool("overnight"))

    val vx: BigInteger = m[x]; val vr: Rational = m[r]; val vp: Boolean = m[p]; val vb: Byte = m[b]
    val vc: Colour = m[colour]; val vmem: Expr<*> = m[mem]; val vxs: List<BigInteger> = m[xs]; val vvisit: Visit = m[visit]

    val i: Int = m.int(x); val l: Long = m.long(x); val ii: List<Int> = m.ints(xs); val ll: List<Long> = m.longs(xs)
    val ri: Int = m.int(r); val rl: Long = m.long(r); val rii: List<Int> = m.ints(rs); val rll: List<Long> = m.longs(rs)   // a real term as a whole number
    val d: Double = m.double(r)
    val fraction: Pair<BigInteger, BigInteger> = vr.num to vr.den
    val converted: Triple<Int, Long, Double> = Triple(vr.toIntExact(), vr.toLongExact(), vr.toDouble())
}
