@file:MustUseReturnValues

package xyz.faber.z3

import com.microsoft.z3.AlgebraicNum
import com.microsoft.z3.BoolSort
import com.microsoft.z3.Expr
import com.microsoft.z3.Model
import com.microsoft.z3.Optimize
import com.microsoft.z3.ParamDescrs
import com.microsoft.z3.Params
import com.microsoft.z3.Solver
import com.microsoft.z3.Status
import com.microsoft.z3.Z3Exception
import java.math.BigInteger
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.InvocationKind
import kotlin.contracts.contract
import kotlin.time.Duration

/** What Z3's Solver and Optimize share. A function that takes an Engine can feed either. */
sealed class Engine(val z3: Z3, assertedBefore: Int) {
    // Tracking constant -> label. Kept outside the variable registry, so a label can repeat.
    // An entry outlives the scope its constraint was added in. That is harmless for a core, which cannot hold a
    // popped constant, but the map only grows: truncating it on pop is the remedy, should an engine ever add labelled
    // constraints in scopes in a loop long enough for the map to matter.
    private val labels = HashMap<Expr<BoolSort>, String>()

    /** How many asserted constraints have no label. An adopted raw engine starts with the ones it came with. */
    private var unlabelled = assertedBefore
    private val unlabelledAtPush = ArrayDeque<Int>()

    /** What [configure] last set, in milliseconds: a per-call timeout puts it back. */
    private var configuredTimeout = NO_TIMEOUT

    fun add(vararg constraints: BoolTerm): Unit = add(constraints.asList())

    fun add(constraints: Iterable<BoolTerm>) {
        val raws = constraints.map { own(it); it.raw }   // every term is checked before the first is asserted
        raws.forEach(::rawAdd)
        unlabelled += raws.size
    }

    /** A labelled constraint: the label comes back in [Unsat.core]. */
    fun add(label: String, constraint: BoolTerm) {
        own(constraint)
        val tracker = z3.ctx.mkFreshConst("label", z3.ctx.boolSort)
        rawAssertAndTrack(constraint.raw, tracker)
        labels[tracker] = label
    }

    fun addRaw(constraint: Expr<BoolSort>): Unit = add(z3.bool.wrap(constraint))   // wrap rejects another Z3's expression

    /** Push, run [block], pop. */
    @OptIn(ExperimentalContracts::class)
    inline fun <T> scoped(block: () -> T): T {
        contract {
            callsInPlace(block, InvocationKind.EXACTLY_ONCE)
            returnsResultOf(block)   // the unused-return-value checker looks at the block's last expression, as it does for `run`
        }
        push()
        try {
            return block()
        } finally {
            pop()
        }
    }

    /**
     * Z3 parameters by name, validated immediately. A value is a Boolean, Int, Double, String, or a Duration, which
     * is sent as whole milliseconds; a Duration that is not positive counts as one millisecond. A standing timeout
     * belongs here, as `configure("timeout" to 30.seconds)`: a `solve(timeout = ..)` holds for that one call only.
     * Every timeout is best effort: Z3 stops when it gets round to it.
     */
    fun configure(vararg params: Pair<String, Any>) {
        val rawParams = z3.ctx.mkParams()
        for ((name, value) in params) when (value) {
            is Boolean -> rawParams.add(name, value)
            is Int -> rawParams.add(name, value)
            is Double -> rawParams.add(name, value)
            is String -> rawParams.add(name, value)
            is Duration -> rawParams.add(name, value.millis())
            else -> throw IllegalArgumentException(
                "Parameter $name has the value $value (${value::class.simpleName}): " +
                    "a parameter takes a Boolean, Int, Double, String or Duration."
            )
        }
        try {
            rawParameterDescriptions.validate(rawParams)
        } catch (e: Z3Exception) {
            // Z3 appends, on a line of its own, the list of every legal parameter: about 14,000 characters.
            throw IllegalArgumentException(e.message.orEmpty().substringBefore("\nLegal parameters are:").trim(), e)
        }
        rawSetParameters(rawParams)
        when (val timeout = params.lastOrNull { it.first == "timeout" }?.second) {   // validated: an Int or a Duration
            is Int -> configuredTimeout = timeout
            is Duration -> configuredTimeout = timeout.millis()
        }
    }

    @PublishedApi internal abstract fun push()
    @PublishedApi internal abstract fun pop()

    // An engine's `push` and `pop` call these two, so that Unsat.coreIsPartial forgets the constraints of a dropped scope.
    protected fun saveScope(): Unit = unlabelledAtPush.addLast(unlabelled)
    protected fun restoreScope() {
        unlabelled = unlabelledAtPush.removeLast()
    }

    /** The ownership check of every entry point: a term of another [Z3] must not reach a raw call. */
    protected fun own(t: Term<*>): Unit = z3.own(t)

    /** One check. [timeout] is set for this call and what [configure] last set is put back afterwards. */
    protected fun outcome(assuming: Array<out BoolTerm>, timeout: Duration?): Outcome {
        val assumptions = assuming.map { own(it); it.raw }.toTypedArray()
        val status = if (timeout == null) rawCheck(assumptions) else {
            setTimeout(timeout.millis())
            try {
                rawCheck(assumptions)
            } finally {
                setTimeout(configuredTimeout)
            }
        }
        return when (status) {
            Status.SATISFIABLE -> Sat(Z3Model(z3, rawModel))
            Status.UNSATISFIABLE -> {
                // The raw core also holds the assumptions of this call: they are not labels and are left out.
                val core = rawUnsatCore.mapNotNull { labels[it] }
                // An empty core names nothing, so it is not the whole story: the engine produced none.
                Unsat(core, unlabelled > 0 || assuming.isNotEmpty() || core.isEmpty())
            }
            Status.UNKNOWN -> Unknown(rawReasonUnknown)
        }
    }

    private fun setTimeout(millis: Int): Unit = rawSetParameters(z3.ctx.mkParams().apply { add("timeout", millis) })

    // Z3's Solver and Optimize share no interface: this is how the code above reaches whichever one it is.
    protected abstract fun rawAdd(constraint: Expr<BoolSort>)
    protected abstract fun rawAssertAndTrack(constraint: Expr<BoolSort>, tracker: Expr<BoolSort>)
    protected abstract fun rawCheck(assumptions: Array<Expr<BoolSort>>): Status
    protected abstract val rawModel: Model
    protected abstract val rawUnsatCore: Array<out Expr<BoolSort>>
    protected abstract val rawReasonUnknown: String
    protected abstract val rawParameterDescriptions: ParamDescrs
    protected abstract fun rawSetParameters(params: Params)

    @Deprecated(HOST_BOOLEAN, level = DeprecationLevel.ERROR)
    fun add(vararg constraints: Boolean): Unit = TODO()

    @Deprecated(HOST_BOOLEAN, level = DeprecationLevel.ERROR)
    fun add(label: String, constraint: Boolean): Unit = TODO()
}

/** Created with `solver()`; `Z3Solver(z3, rawSolver)` adopts a raw solver such as one built from a tactic. */
class Z3Solver(z3: Z3, val raw: Solver = z3.ctx.mkSolver()) : Engine(z3, raw.assertions.size) {
    override fun push() {
        raw.push()
        saveScope()
    }

    override fun pop() {
        raw.pop()
        restoreScope()
    }

    override fun rawAdd(constraint: Expr<BoolSort>): Unit = raw.add(constraint)
    override fun rawAssertAndTrack(constraint: Expr<BoolSort>, tracker: Expr<BoolSort>): Unit = raw.assertAndTrack(constraint, tracker)
    override fun rawCheck(assumptions: Array<Expr<BoolSort>>): Status = raw.check(*assumptions)
    override val rawModel: Model get() = raw.model
    override val rawUnsatCore: Array<out Expr<BoolSort>> get() = raw.unsatCore
    override val rawReasonUnknown: String get() = raw.reasonUnknown
    override val rawParameterDescriptions: ParamDescrs get() = raw.parameterDescriptions
    override fun rawSetParameters(params: Params): Unit = raw.setParameters(params)

    /**
     * [timeout] applies to this call only, and afterwards the timeout that [configure] last set is back: a standing
     * timeout belongs in `configure("timeout" to ..)`. A [Duration] that is not positive counts as one millisecond.
     * Every timeout is best effort: Z3 stops when it gets round to it.
     */
    fun solve(vararg assuming: BoolTerm, timeout: Duration? = null): Outcome = outcome(assuming, timeout)

    /**
     * Is the solution unique in the listed terms? [timeout] applies to each of the two checks. Vectors and lists of
     * terms are listed in the same way, through the extensions of the same name.
     */
    fun solveUnique(first: Term<*>, vararg more: Term<*>, timeout: Duration? = null): UniqueOutcome =
        uniqueIn(listOf(first, *more), timeout)

    /** What every form of `solveUnique` asks, of [listed], the terms it was given. */
    internal fun uniqueIn(listed: List<Term<*>>, timeout: Duration?): UniqueOutcome {
        val terms = owned(listed)
        return when (val found = outcome(emptyArray(), timeout)) {
            is Unsat -> found
            is Unknown -> found
            is Sat -> scoped {
                raw.add(differsFrom(found.model, terms))
                when (val second = outcome(emptyArray(), timeout)) {
                    is Unsat -> Unique(found.model)
                    // What modelOrThrow will say is put into words here: the Z3 is open now and may not be then.
                    is Sat -> Ambiguous(found.model, second.model).also { it.message = differences(it, terms) ?: it.message }
                    is Unknown -> Undecided(found.model, second.reason)
                }
            }
        }
    }

    /**
     * At most [limit] models that differ in the listed terms; a list shorter than [limit] is complete.
     * Throws [IncompleteEnumerationException] if a check answers unknown. [timeout] applies to each check.
     * Vectors and lists of terms are listed in the same way, through the extensions of the same name.
     */
    fun solutions(first: Term<*>, vararg more: Term<*>, limit: Int, timeout: Duration? = null): List<Z3Model> =
        solutionsIn(listOf(first, *more), limit, timeout)

    /** What every form of `solutions` lists, for [listed], the terms it was given. */
    internal fun solutionsIn(listed: List<Term<*>>, limit: Int, timeout: Duration?): List<Z3Model> {
        val terms = owned(listed)
        require(limit >= 1) { "The limit of solutions must be at least 1, but it is $limit." }
        val found = ArrayList<Z3Model>()
        return scoped {
            while (found.size < limit) {
                when (val next = outcome(emptyArray(), timeout)) {
                    is Unsat -> break
                    is Unknown -> throw IncompleteEnumerationException(found, next.reason)
                    is Sat -> {
                        found += next.model
                        if (found.size < limit) raw.add(differsFrom(next.model, terms))
                    }
                }
            }
            found
        }
    }

    /**
     * The [listed] terms, each checked to be of this solver's [Z3] before any reaches a raw call. A term named twice
     * is kept once, so that it counts once in what [UniqueOutcome.modelOrThrow] says.
     */
    private fun owned(listed: List<Term<*>>): List<Term<*>> {
        val terms = listed.onEach(::own).distinct()   // after the check: the equality of terms is a raw call
        require(terms.isNotEmpty()) { "No term is listed: solveUnique and solutions ask about the listed terms, so there must be at least one." }
        return terms
    }

    /**
     * Holds when a term of [terms] differs from its value in [model]. The value is the model's own expression, so no
     * Kotlin value is needed and an irrational one works. Added through [raw], not `add`, so that it is not counted
     * as an unlabelled constraint of the caller's.
     */
    private fun differsFrom(model: Z3Model, terms: List<Term<*>>): Expr<BoolSort> =
        z3.ctx.mkOr(*terms.map { z3.ctx.mkNot(z3.ctx.mkEq(it.raw, model.raw.eval(it.raw, true))) }.toTypedArray())
}

// The forms for vectors and for lists are extensions, where the form for terms is a member. A member is tried first,
// so a reference such as `s::solveUnique` still means the form for terms, and a list form of the caller's own, which
// a project had to write before these existed, is still the one called.

/** Is the solution unique in every coordinate of the listed vectors? With a single term as well: `solveUnique(v.terms + t)`. */
fun Z3Solver.solveUnique(first: TermVec<*, *>, vararg more: TermVec<*, *>, timeout: Duration? = null): UniqueOutcome =
    uniqueIn(listOf(first, *more).flatMap { it.terms }, timeout)

/** Is the solution unique in every term of the listed lists? Throws IllegalArgumentException when they hold no term at all. */
fun Z3Solver.solveUnique(first: Iterable<Term<*>>, vararg more: Iterable<Term<*>>, timeout: Duration? = null): UniqueOutcome =
    uniqueIn(listOf(first, *more).flatten(), timeout)

/** Models that differ in a coordinate of the listed vectors, as [Z3Solver.solutions] lists them for terms. */
fun Z3Solver.solutions(first: TermVec<*, *>, vararg more: TermVec<*, *>, limit: Int, timeout: Duration? = null): List<Z3Model> =
    solutionsIn(listOf(first, *more).flatMap { it.terms }, limit, timeout)

/** Models that differ in a term of the listed lists. Throws IllegalArgumentException when they hold no term at all. */
fun Z3Solver.solutions(first: Iterable<Term<*>>, vararg more: Iterable<Term<*>>, limit: Int, timeout: Duration? = null): List<Z3Model> =
    solutionsIn(listOf(first, *more).flatten(), limit, timeout)

/** Created with `optimizer()`. Several objectives are lexicographic in call order; the optimum is `model[term]`. */
class Z3Optimizer(z3: Z3, val raw: Optimize = z3.ctx.mkOptimize()) : Engine(z3, raw.assertions.size) {
    // What minimize and maximize registered, in call order. Z3 forgets a handle on Pop, so `pop` cuts the list back.
    private val objectives = ArrayList<Pair<Term<*>, Optimize.Handle<*>>>()
    private val registeredAtPush = ArrayDeque<Int>()   // objectives.size

    override fun push() {
        raw.Push()
        saveScope()
        registeredAtPush.addLast(objectives.size)
    }

    override fun pop() {
        raw.Pop()
        restoreScope()
        objectives.subList(registeredAtPush.removeLast(), objectives.size).clear()
    }

    override fun rawAdd(constraint: Expr<BoolSort>): Unit = raw.Add(constraint)
    override fun rawAssertAndTrack(constraint: Expr<BoolSort>, tracker: Expr<BoolSort>): Unit = raw.AssertAndTrack(constraint, tracker)
    override fun rawCheck(assumptions: Array<Expr<BoolSort>>): Status = raw.Check(*assumptions)
    override val rawModel: Model get() = raw.model
    override val rawUnsatCore: Array<out Expr<BoolSort>> get() = raw.unsatCore
    override val rawReasonUnknown: String get() = raw.reasonUnknown
    override val rawParameterDescriptions: ParamDescrs get() = raw.parameterDescriptions
    override fun rawSetParameters(params: Params): Unit = raw.setParameters(params)

    fun minimize(t: IntTerm): Unit = objective(t, maximize = false)
    fun minimize(t: RealTerm): Unit = objective(t, maximize = false)
    /** In the signed order for a signed sort. */
    fun minimize(t: BvTerm<*>): Unit = objective(t, maximize = false)
    fun maximize(t: IntTerm): Unit = objective(t, maximize = true)
    fun maximize(t: RealTerm): Unit = objective(t, maximize = true)
    fun maximize(t: BvTerm<*>): Unit = objective(t, maximize = true)

    private fun objective(t: Term<*>, maximize: Boolean) {
        own(t)
        val expr = if (t is BvTerm<*> && t.sort.signed) {
            // Z3 orders bit-vectors unsigned. Adding 2^(width-1) maps the signed order onto the unsigned one.
            val width = t.sort.width
            z3.ctx.mkBVAdd(t.raw, z3.ctx.mkBV(BigInteger.ONE.shiftLeft(width - 1).toString(), width))
        } else t.raw
        objectives += t to if (maximize) raw.MkMaximize(expr) else raw.MkMinimize(expr)
    }

    fun soft(constraint: BoolTerm, weight: Int = 1, group: String = "") {
        own(constraint)
        raw.AssertSoft(constraint.raw, weight, group)
    }

    /**
     * Throws if there is nothing to optimise: no objective and no soft constraint. An objective registered through
     * [raw] counts and is optimised, but it is never reported as [Unbounded] or [NotAttained]: its handle is the caller's.
     * [timeout] is as for [Z3Solver.solve]: this call only, at least one millisecond, best effort.
     */
    fun solve(vararg assuming: BoolTerm, timeout: Duration? = null): OptOutcome {
        // Asked of Z3, not counted here: an objective or a soft constraint may have come in through `raw`. Z3 lists a
        // group of soft constraints as one objective and forgets both on Pop.
        check(raw.objectives.isNotEmpty()) {
            "This optimizer has no objective and no soft constraint, so there is nothing to optimise. " +
                "Call minimize, maximize or soft first, or use a solver."
        }
        val result = outcome(assuming, timeout)
        if (result !is Sat) return result
        // In call order, as the objectives are lexicographic. Both bounds are inspected: the value alone (the lower
        // bound) misses a strict bound once a later objective or a soft constraint exists.
        for ((term, handle) in objectives) {
            val bounds = listOf(handle.lower, handle.upper)
            if (bounds.any { it.leaf("oo") != null }) return Unbounded(term, result.model)
            for (bound in bounds) {
                val epsilon = bound.leaf("epsilon") ?: continue
                val limit = bound.substitute(epsilon, z3.ctx.mkReal(0)).simplify()
                if (limit is AlgebraicNum) return NotAttained(term, limit.toDouble(), null, result.model)   // irrational
                val exact = rationalOf(limit)
                return NotAttained(term, exact.toDouble(), exact, result.model)
            }
        }
        return result
    }

    /**
     * The leaf (an application with no arguments) called [name] in a bound of an objective, where Z3 writes infinity as
     * `oo` and an infinitesimal as `epsilon`. Never matched on printed text: an irrational value prints as
     * `(root-obj ...)`, which contains `oo`.
     */
    private fun Expr<*>.leaf(name: String): Expr<*>? =
        if (!isApp) null else if (numArgs == 0) takeIf { funcDecl.name.toString() == name } else args.firstNotNullOfOrNull { it.leaf(name) }
}

sealed interface OptOutcome
sealed interface Outcome : OptOutcome
sealed interface UniqueOutcome {
    /**
     * The model of a [Unique]. Throws [NoModelException] for [Unsat] and [Unknown], as `solve().modelOrThrow()` does,
     * and [NotUniqueException] for [Ambiguous] and [Undecided].
     *
     * A member, where [OptOutcome] has an extension: [Unsat] and [Unknown] are answers of both kinds, and a second
     * extension would make the call ambiguous for them.
     */
    fun modelOrThrow(): Z3Model = when (this) {
        is Unique -> model
        is Unsat -> throw NoModelException(this)
        is Unknown -> throw NoModelException(this)
        is Ambiguous -> throw NotUniqueException(this, message)
        is Undecided ->
            throw NotUniqueException(this, "A solution exists, but it is not proven to be the only one: Z3 gave up with the reason \"$reason\".")
    }
}

data class Sat(val model: Z3Model) : Outcome

/**
 * [core] holds the labels of the labelled constraints involved. [coreIsPartial] is true when unlabelled constraints
 * exist, when the call had assumptions, which are not labels and are not listed, or when the engine produced no core
 * at all, as a solver built from a tactic does unless `unsat_core` is configured.
 */
data class Unsat(val core: List<String>, val coreIsPartial: Boolean) : Outcome, UniqueOutcome
data class Unknown(val reason: String) : Outcome, UniqueOutcome

/** The objective goes to infinity. [model] satisfies the constraints and is an arbitrary feasible point, not one far out. */
data class Unbounded(val objective: Term<*>, val model: Z3Model) : OptOutcome

/**
 * The objective approaches [limit] without reaching it. [exactLimit] is null when the limit is irrational.
 * [model] satisfies the constraints and is not close to the limit: it is an arbitrary feasible point.
 */
data class NotAttained(val objective: Term<*>, val limit: Double, val exactLimit: Rational?, val model: Z3Model) : OptOutcome

data class Unique(val model: Z3Model) : UniqueOutcome
data class Ambiguous(val first: Z3Model, val second: Z3Model) : UniqueOutcome {
    /**
     * What [modelOrThrow] says. `solveUnique` puts the terms that differ here; an Ambiguous made by hand, or by `copy`,
     * has this text, and so has one for which no term is known to differ, because Z3 could not compare the values.
     * Declared in the body, so that it is no part of the constructor, of `copy` or of equality.
     */
    internal var message: String = "The solution is not unique: two solutions differ in the terms asked about."
}

/** A solution exists; uniqueness is not proven. */
data class Undecided(val model: Z3Model, val reason: String) : UniqueOutcome

/** The message says which outcome it was and why that has no model to give. It never prints a model. */
class NoModelException(val outcome: OptOutcome) : IllegalStateException(
    when (outcome) {
        is Sat -> "Sat: there is a model."
        is Unsat -> "Unsat: the constraints and assumptions cannot all hold." +
            if (outcome.core.isEmpty()) "" else " The labelled constraints involved: ${outcome.core.joinToString()}."
        is Unknown -> "Unknown: Z3 gave up with the reason \"${outcome.reason}\"."
        is Unbounded -> "Unbounded: the objective${named(outcome.objective)} has no bound, so there is no optimum."
        is NotAttained -> "NotAttained: the objective${named(outcome.objective)} approaches ${outcome.exactLimit ?: outcome.limit} " +
            "and never reaches it, so there is no optimum."
    }
)

/**
 * What `solveUnique(..).modelOrThrow()` throws when a solution exists and is not known to be the only one: [outcome]
 * is an [Ambiguous] or an [Undecided]. For an [Ambiguous] from `solveUnique` the message lists the terms that are
 * known to differ.
 */
class NotUniqueException(val outcome: UniqueOutcome, message: String) : IllegalStateException(message)

/** What `solutions` throws when a check answers unknown; [found] holds the models found so far. */
class IncompleteEnumerationException(val found: List<Z3Model>, val reason: String) :
    IllegalStateException("enumeration stopped after ${found.size} models: $reason")

/** The model of a [Sat]; throws [NoModelException] for everything else. */
fun OptOutcome.modelOrThrow(): Z3Model = (this as? Sat)?.model ?: throw NoModelException(this)

/** The model of a [Sat], null for a proven [Unsat]; throws [NoModelException] for everything else. */
fun OptOutcome.modelOrNull(): Z3Model? = if (this is Unsat) null else modelOrThrow()

/**
 * The message for an [Ambiguous] that `solveUnique` made of [terms]: the terms whose values differ, five at most, each
 * with both values as `model[term]` reads them, so a signed bit-vector shows as a signed number. A value with no such
 * reading, as an irrational one, shows as Z3 prints it. Every line here is a raw call and needs the Z3 open.
 *
 * Null when there is nothing to say: no term is known to differ, or the text could not be made. A term class of the
 * caller's may throw anything from its `read` or its `toString`, and none of it may cost the caller the answer.
 */
internal fun differences(ambiguous: Ambiguous, terms: List<Term<*>>): String? {
    val (first, second) = ambiguous
    fun value(model: Z3Model, term: Term<*>): String =
        try { brief(model[term]) } catch (_: Throwable) { brief(model.raw.eval(term.raw, true)) }
    try {
        // The second model is asked whether the term has its first value. Comparing the two values as expressions
        // would not do: Z3 makes a new expression each time it writes down an irrational value. A term differs when
        // the answer is false. Z3 may give none, as for the floor of an irrational value: that term is not known to differ.
        val differing = terms.filter { second.raw.eval(first.z3.ctx.mkEq(it.raw, first.raw.eval(it.raw, true)), true).isFalse }
        if (differing.isEmpty()) return null
        val count = when {
            terms.size == 1 -> "the term asked about differs"
            differing.size == 1 -> "1 of the ${terms.size} terms asked about differs"
            else -> "${differing.size} of the ${terms.size} terms asked about differ"
        }
        val listed = differing.take(5).map {
            val (one, other) = value(first, it) to value(second, it)
            // Two long values can be cut before the place that tells them apart.
            "  ${brief(it)} = $one " + if (one == other) "(the two values differ beyond what is shown)" else "or $other"
        }
        val rest = if (differing.size > 5) listOf("  and ${differing.size - 5} more") else emptyList()
        return (listOf("The solution is not unique: $count between two solutions.") + listed + rest).joinToString("\n")
    } catch (_: Throwable) {
        return null
    }
}

/** " x" for the objective x, and nothing once its Z3 is closed: the text of a term is a raw call, which throws then. */
private fun named(objective: Term<*>): String = try { " " + brief(objective) } catch (_: Exception) { "" }

/** The text of a term or of a value as a message shows it: on one line and no longer than 80 characters. */
internal fun brief(shown: Any?): String = shown.toString().replace(Regex("\\s+"), " ").let { if (it.length <= 80) it else it.take(77) + "..." }

/** Z3's "no timeout" is 4294967295, which as the Java `int` a parameter takes is -1. */
private const val NO_TIMEOUT = -1

/** Whole milliseconds as Z3 takes a timeout. At least 1: Z3 reads 0 as "no timeout". */
private fun Duration.millis(): Int = inWholeMilliseconds.coerceIn(1, Int.MAX_VALUE.toLong()).toInt()
