# z3-kt

A typed Kotlin API for the [Z3](https://github.com/Z3Prover/z3) SMT solver: a small layer over Z3's Java binding.
Constraints read like the mathematics they encode, and the slips the raw binding makes easy either do not compile or
fail on the line that makes them. The library is young, and the API may still change. It needs JDK 17 or later and
Kotlin 2.5, and it brings Z3 with it; [Getting the library](#getting-the-library) has the details.

```kotlin
import xyz.faber.z3.*

fun main() = z3 {
    val x by int; val y by int               // two integer variables, named x and y
    val s = solver()
    s.add(x + y eq 10, x - y eq 4)           // two constraints
    val model = s.solve().modelOrThrow()     // the model when the constraints can be met, an exception otherwise
    println(model.int(x))                    // 7
}
```

A longer example asks an optimizer for a minimum and handles every outcome that Z3 can report:

```kotlin
import xyz.faber.z3.*

// An integer programme on an optimizer, with every outcome handled. A rota: patterns[p] lists the days that shift
// pattern p covers, and day d needs exactly need[d] people. Everyone hired works one pattern. How few can be hired?
fun fewestHires(patterns: List<List<Int>>, need: List<Int>): Int = z3 {
    val opt = optimizer()
    val hired = int.list("hired", patterns.size)
    opt.add(hired.map { it ge 0 })
    for ((day, people) in need.withIndex())
        opt.add(hired.filterIndexed { p, _ -> day in patterns[p] }.sum() eq people)   // for a day no pattern covers, the sum is 0
    val total = hired.sum()
    opt.minimize(total)
    when (val r = opt.solve()) {
        is Sat -> r.model.int(total)
        is Unsat -> throw IllegalStateException("No rota meets the need.")
        is Unknown -> throw IllegalStateException("Z3 gave up: ${r.reason}")
        is Unbounded, is NotAttained -> error("no minimum")
    }
}
```

This function, three other small programs and twelve further examples (a sudoku, scheduling, unsat cores, strings,
threads and others) are tests in
[`src/test/kotlin/xyz/faber/z3/examples`](src/test/kotlin/xyz/faber/z3/examples).

## What can still go wrong

A Kotlin `Boolean` where a constraint is expected, `<` between two terms, `/` on an Int term, `a or b and c` on
booleans, a vector plus a number or a list and a `when` that forgets `Unknown` do not compile. Six things remain.

1. **`==` between two terms compiles, and it is structural.** It asks whether the two are the same expression and
   answers on the spot, so `if (a == b)` is silently wrong. Write `ite(a eq b, ..)`. A vector and a data class made of
   terms compare in the same way, and neither is ever equal to a plain Kotlin value: for a vector `p` and a data
   class `Pos` of your own, `p == Pos(1, 2)` compiles and is false, where `p eq int.vecOf(1, 2)` was meant.

   ```kotlin
   val fee = if (x == y) int.of(0) else int.of(5)   // always 5; what was meant is ite(x eq y, int.of(0), 5)
   ```

2. **`+` and `-` between two lists of terms are Kotlin's.** They join the lists and remove elements; they do not add
   or subtract term by term. For that, use a vector. The same holds for `v.terms - w.terms`, which is a list minus a
   list, and for a list of vectors. A list on the left of a vector compiles too, though `v + xs` does not: `xs + v` is
   the list `xs` with the vector as one more element, no sum and no constraint, and `model[xs - v]` reads `xs`.

   ```kotlin
   val gap = (xs - ys).sum()   // xs.sum(), as no term of ys is in xs; what was meant is (v - w).terms.sum() on vectors
   ```

3. **A completed read looks like a determined value.** A model gives every variable a value, also one that no
   constraint mentions or that the constraints leave free, and nothing marks it. When it matters whether a value was
   forced, ask `solveUnique`.

   ```kotlin
   s.add(x gt 0); val n = s.solve().modelOrThrow().int(spare)   // 0, though no constraint mentions spare
   ```

4. **Timeouts are best effort.** Z3 stops when it gets round to it, and a hard check has run a minute past a timeout
   of 30 seconds. `withTimeout` or coroutine cancellation around `solve()` has no effect at all, because `solve()` is
   a blocking native call: pass `solve(timeout = ..)`. That timeout holds for the one call, and afterwards the timeout
   that `configure` last set is back, so a standing timeout belongs in `configure("timeout" to 30.seconds)`.

   ```kotlin
   val outcome = s.solve(timeout = 30.seconds)   // Unknown when Z3 stops; withTimeout(30.seconds) { s.solve() } stops nothing
   ```

5. **Bit-vector infix precedence.** `and`, `or`, `xor`, `shl`, `shr` and `ushr` on bit-vectors are infix functions,
   and all infix functions share one precedence, from left to right, below arithmetic. Kotlin's own `Long` behaves the
   same; C and Java do not.

   ```kotlin
   val masked = flags or extra and mask   // (flags or extra) and mask, where C and Java read flags | (extra & mask)
   ```

6. **Terms escaping the block.** A term, model or engine that leaves its `z3 { }` block belongs to a closed context.

   ```kotlin
   val x = z3 { int("x") }   // compiles; the context is closed, so x + 1 throws Z3's "Context closed"
   ```

Two smaller things mislead. A function of your own that passes a `Number` on, such as
`fun scaled(r: RealTerm, by: Number) = r * by`, gets the check for a `Double` when the line runs and not from the
compiler: `scaled(r, 0.5)` compiles and throws `IllegalArgumentException`, and so does `real.vecOf(0.5, 1)`, which
takes `Number`s too. And when the compiler names `BvTerm<BigInteger>` for a type that is no bit-vector, that type
simply lacks the operator: the message for `v / 2` and for `v lt w` on vectors names it, and so does the message for
`p * 2` on a class of your own.

## The vocabulary

Inside `z3 { }` the sort objects `bool`, `int`, `real`, `int8` to `int64`, `uint8` to `uint64`, `sbits(n)` and
`ubits(n)` declare variables and make literals. Terms combine with Kotlin's operators, with infix comparisons and with
helpers. In the lines below `s` is a `solver()`.

```kotlin
val x by int; val y by int                               // named after the property
val t = int("t$i")                                       // an explicit name. A name is declared once per z3 { }:
                                                         // in a loop write this, or int.fresh("t")
val xs = int.list("b", n)                                // b_0 .. b_{n-1}; int.grid("c", rows, cols): rows of columns
val p by bool; val q by bool; val r by real
val half = real.of(BigDecimal("0.5"))                    // a literal (java.math.BigDecimal); int.of(3) likewise

s.add(x + 1 eq 2 * y, -x lt y - 3)                       // + - * and unary minus, with a number on either side
s.add(x neq 3, x le 9, x gt 0, x ge y, x inRange 1..9)   // a comparison takes its number on the right: not 0 le x
s.add((x gt 0) and (y gt 0))                             // comparisons beside `and` need parentheses; or allOf(.., ..)
s.add(anyOf(p, q), !p, p.implies(q), p.iff(q), p.xor(q)) // `and` is the only infix connective
s.add(ite(p, x, 0) eq y, ite(p, q, bool.of(true)))       // one branch of ite may be a number; a Boolean needs bool.of
s.add(abs(x) lt max(y, min(x, t)), distinct(xs), xs.sum() le 10, allOf(xs.map { it ge 0 }))
s.add(atMost(1, listOf(p, q)), countTrue(listOf(p, q)) ge 1)    // also atLeast and exactly
s.add(x.ediv(2) eq y, x.emod(2) eq 1)                    // Euclidean, as Z3 divides: -7 gives -4 and 1
s.add(x.tdiv(2) eq y, x.trem(2) eq 1)                    // truncating, as Kotlin divides: -7 gives -3 and -1
s.add(r / 2 eq half, x.toReal() lt r, r.floor() eq p.toInt())   // Int, Real and Bool mix only through a conversion

val mem by array(int, int); val f by function(int, int)
val c by enumOf<Colour>()                                // enum class Colour { RED, GREEN, BLUE }
s.add(mem[x] eq 7, mem.store(x, y)[x] eq y, c neq Colour.RED)
s.add(forAll(int) { i -> f(i) gt i }, exists(int) { i -> f(i) eq 9 })
// With quantifiers Z3 may run for a long time or answer unknown, also when a solution exists: give solve a timeout.
```

In `ite` at least one branch is a term: `ite(p, 1, 0)` does not compile, because nothing says which sort the two
literals have, so write `ite(p, int.of(1), 0)`. A boolean branch is always a term, `bool.of(true)`.

A vector is several Int or Real terms that are used as one value, such as the coordinates of a point. Its operators
work coordinate by coordinate, so a relation between points is written once and not once for each coordinate.
`real.vec` gives a `RealVec` and `int.vec` an `IntVec`, and both are a `TermVec`.

```kotlin
val a = real.vec("a", 2); val d = real.vec("d", 2)       // a_0, a_1 and d_0, d_1; int.vec likewise
val mid by named { real.vec(it, 2) }                     // named after the property: mid_0 and mid_1
s.add(a eq real.vecOf(1, 2), d - a eq real.vecOf(4, 1))  // a constant becomes a vector with vecOf
s.add(mid * 2 eq a + d)                                  // + - and unary minus, * by a number or a term, eq and neq
val m = s.solve().modelOrThrow()
val middle: List<Rational> = m[mid]                      // [3, 5/2]
val corner: List<Int> = m.ints(d.terms)                  // [5, 3]; d.terms is the list of coordinates, d[0] the first
```

The one rule is that a vector combines only with a vector of the same sort. `a + 1`, `a + x` for a single term,
`a + xs` for a list and an Int vector beside a Real vector do not compile: a constant becomes a vector with
`int.vecOf(..)` or `real.vecOf(..)`, and a list of terms with `TermVec(list)`. Two vectors of different length throw
`IllegalArgumentException` on the line that combines them. A vector is not a list and has no `sum()` or `map { }`;
`a.terms` is the list. A vector is of Int or Real terms only, so `int8.vec(..)` and `bool.vec(..)` do not compile, and
the compiler's first line there, `Cannot infer type for type parameter 'V'. Specify it explicitly.`, advises the wrong
fix.

A name is declared once, so a vector for each pass of a loop or each call of a helper is `real.vec("step$i", 2)`, with
the pass in the name, or `TermVec(List(2) { real.fresh("step") })`.

Give a point `real` coordinates unless every point is known to be whole. With `int` coordinates the constraints are
unsat as soon as they force one point to be fractional, a midpoint for example, and a Real coordinate that is whole
reads as an `Int` all the same, with `model.int(..)`.

For a shape that a vector does not cover, such as terms of two sorts that belong together, write a class of your own.
It reads back as a value of your own when it implements `Symbolic`, `named` gives it a `by`, and it may carry functions
that build constraints. Mark it `@MustUseReturnValues` then: a constraint that such a function builds and nobody adds
is reported like one of the library's, also where `-Xreturn-value-checker=full` is not set. On Kotlin 2.4 the
annotation itself needs `-Xreturn-value-checker=check` or `full`: without that flag it is an error there.

```kotlin
data class Visit(val day: Int, val overnight: Boolean)

@MustUseReturnValues
class SymVisit(val day: IntTerm, val overnight: BoolTerm) : Symbolic<Visit> {
    override fun read(model: Z3Model) = Visit(model.int(day), model[overnight])
    infix fun endsBefore(other: SymVisit): BoolTerm = day + overnight.toInt() lt other.day
}

val stay by named { name -> SymVisit(int("${name}_day"), bool("${name}_overnight")) }   // stay_day and stay_overnight
s.add(stay.day ge 1, stay.overnight, stay endsBefore SymVisit(int.of(3), bool.of(false)))
val visit = s.solveUnique(stay.day, stay.overnight).modelOrThrow()[stay]                // Visit(day=1, overnight=true)
```

`solveUnique` and `solutions` ask about terms, vectors and lists of terms, so the terms of a class of your own are
listed one by one, as in the last line.

A helper that declares variables, makes literals or folds a list (`int("x")`, `int.of(0)`, `xs.sum()`, `allOf(list)`)
takes the `Z3` as its receiver: `fun Z3.total(xs: List<IntTerm>) = xs.sum()`. A helper that only combines terms is an
ordinary function, because a term carries its `Z3`:
`fun between(x: IntTerm, low: IntTerm, high: IntTerm) = (x ge low) and (x le high)`.

## Variables by name

A name is declared once in a `z3 { }`. A variable whose name comes from data, such as a point that several
relations mention, is therefore kept in a map, and one local function declares it at its first mention and returns the
same variable from then on:

```kotlin
val points = mutableMapOf<String, RealVec>()
fun point(name: String) = points.getOrPut(name) { real.vec(name, 2) }
for ((mid, a, b) in midpoints) s.add(point(mid) * 2 eq point(a) + point(b))   // midpoints: Triple("M", "A", "B"), ..
```

When the names are known beforehand, `val points = names.associateWith { real.vec(it, 2) }` declares them all, and
`fun point(name: String) = points.getValue(name)` throws for a name that is not among them. `positionOf` in the
[examples](src/test/kotlin/xyz/faber/z3/examples/Programs.kt) is a whole program of the first form.

## Getting the library

Releases are published to Maven Central under `xyz.faber:z3-kt`. The badge shows the newest version; put it,
without the `v`, in the place of `<version>`:

[![Maven Central](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Frepo1.maven.org%2Fmaven2%2Fxyz%2Ffaber%2Fz3-kt%2Fmaven-metadata.xml&label=Maven%20Central)](https://central.sonatype.com/artifact/xyz.faber/z3-kt)

```kotlin
// build.gradle.kts
repositories { mavenCentral() }
dependencies { implementation("xyz.faber:z3-kt:<version>") }   // Z3 itself comes along
```

It needs:

- **JDK 17 or later**, to compile against it and to run it. The Kotlin JVM target must be 17 or later as well. Gradle
  takes it from the JDK or the toolchain. In Maven set `<kotlin.compiler.jvmTarget>17</kotlin.compiler.jvmTarget>`:
  the plugin's default is 1.8, and the compiler then reports `Cannot inline bytecode built with JVM target 17 into
  bytecode that is being built with JVM target 1.8`.
- **Kotlin 2.5.** The library is compiled with Kotlin 2.5.0 and depends on `kotlin-stdlib` 2.5.0. A project on Kotlin
  2.4 can still compile against it, with two things to know. Its compiler checks for unused results only when asked
  (see [Recommended settings](#recommended-settings)). And it should run with `kotlin-stdlib` 2.5.0: Gradle picks that
  version by itself, while a Maven project that declares `kotlin-stdlib` itself keeps its own version and should raise
  it. A project on Kotlin 2.3 or older cannot use the library: the compiler reports `Module was compiled with an
  incompatible version of Kotlin`.
- **No installed Z3.** Z3 5.3.3 arrives as a dependency of the library, `tools.aqua:z3-turnkey:5.3.3`, which bundles
  Z3's native libraries and loads the one for the platform at run time.
  [Its documentation](https://github.com/tudo-aqua/z3-turnkey) lists Linux and macOS on x86-64 and AArch64 and
  Windows on x86-64. The Linux libraries need a system whose C library is glibc, so not Alpine, and the documentation
  says which glibc: 2.39 on x86-64 and 2.38 on AArch64, as in Ubuntu 24.04. z3-kt itself is tested on Linux x86-64
  only.

To try changes that are not released yet, clone this repository and include the clone as a composite build. The
dependency line stays as it is: the clone takes the place of the published artifact, whatever version the line names.
Gradle then builds the library from source, with JDK 25, which it downloads when none is installed.

```kotlin
// settings.gradle.kts of your project
includeBuild("../z3-kt")   // the path to your clone of this repository
```

## Recommended settings

In the project that uses the library, pass the first three of these flags to the Kotlin compiler and the last one to
the JVM that runs your program and your tests:

```
-Xwarning-level=RETURN_VALUE_NOT_USED:error
-Xwarning-level=RETURN_VALUE_NOT_USED_COERCION:error
-Xreturn-value-checker=full
--enable-native-access=ALL-UNNAMED
```

```kotlin
// build.gradle.kts
kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xwarning-level=RETURN_VALUE_NOT_USED:error",
            "-Xwarning-level=RETURN_VALUE_NOT_USED_COERCION:error",
            "-Xreturn-value-checker=full",
        )
    }
}
tasks.withType<JavaExec>().configureEach { jvmArgs("--enable-native-access=ALL-UNNAMED") }
tasks.withType<Test>().configureEach { jvmArgs("--enable-native-access=ALL-UNNAMED") }
```

With Kotlin 2.5 and without the compiler flags, a library result that nobody uses is a warning: a constraint that is
built and not added (`x gt 0` on a line of its own, or `xs.forEach { it ge 0 }`), a continuation line that starts with
`- y`, a `solve()` whose outcome is dropped. The first two flags make it an error. The third extends the check to
results dropped by your own functions, such as a helper that returns a constraint. The JVM flag silences the warning
that JDK 24 and later print about the native library Z3 loads.

Kotlin 2.4 does not run this check unless it is asked to: without `-Xreturn-value-checker` it reports nothing, also
when the first two flags are set. On Kotlin 2.4 pass all three flags, or `-Xreturn-value-checker=check` for warnings
about library results only.

The compiler flags apply to every file of the module, not only to solver code: `-Xreturn-value-checker=full` makes
each of your own functions that returns a value must-use. Expect a handful of errors in existing code. Mark a function
whose result may be dropped with `@IgnorableReturnValue`, write `val _ = f()` at a call, or keep the solver code in a
module of its own and set the flags there.

The return-value checker does not report a constraint that is kept in a `val` and never added. The compiler flag
`-Wextra` does, as long as nothing else uses the `val`: it reports the unused `val` with the warning
`Variable is unused`. `-Xwarning-level=UNUSED_VARIABLE:error` makes that warning an error, but only together with
`-Wextra`: on its own it reports nothing. In existing code `-Wextra` reports every other unused variable as well.

## The two engines and their outcomes

`solver()` gives a `Z3Solver` and `optimizer()` a `Z3Optimizer`. They are Z3's own `Solver` and `Optimize`, and a
function that takes an `Engine` can feed either. Both have

- `add(..)` for constraints,
- `add("label", ..)` for a constraint that an unsat core can name,
- `scoped { }` for constraints that are dropped when the block ends, and
- `configure("name" to value)` for Z3 parameters, which are validated at once.

The optimizer adds `minimize`, `maximize` and `soft`. Several objectives are lexicographic in the order of the calls,
a signed bit-vector objective is optimised in signed order, and there is no handle: the optimum is `model[term]`.

`solve()` returns a sealed outcome, so a `when` over it needs no `else` and a forgotten case does not compile.

- A solver answers `Sat(model)`, `Unsat(core, coreIsPartial)` or `Unknown(reason)`.
- An optimizer can also answer `Unbounded`, when the objective goes to infinity, and `NotAttained`, when it approaches
  `limit` without reaching it, as in maximising `r` under `r lt 5`.

`modelOrThrow()` is the short form when only `Sat` will do; `modelOrNull()` is null for a proven `Unsat` and throws
for everything else that is not `Sat`.

`Unsat.core` lists the labels of the labelled constraints involved. `coreIsPartial` is true when unlabelled
constraints exist, when the call had assumptions as in `solve(x gt 0)` (they are not labels and are not listed), or
when the engine produced no core at all, as a solver built from a tactic does unless `unsat_core` is configured.

From a model, `model[x]` has the term's own type (`BigInteger` for an Int term, `Rational` for a Real term, `Long` for
an `int64`, a list of values for a vector), and `model.int(x)` and `model.long(x)` are exact: they throw rather than
truncate. They read a Real term too, as the whole number it is: for a fraction `model.int(r)` throws
`ArithmeticException` with a message that names the term and its value, such as
`p_0 is 3/2, which is not a whole number.` `model.ints(..)` and `model.longs(..)` read a list of terms in the same
way. A `Rational` is an exact fraction with `num`, `den`, `toIntExact()`, `toLongExact()` and `toDouble()`.

A read of a term that Z3 leaves unevaluated throws `ArithmeticException`, for every sort that reads back as a Kotlin
value: a quantified formula, which a model does not decide, the `floor` of an irrational value, or a Real term whose
value is irrational, where the message says to use `model.double(r)`. An array and a term of a `sortOf` sort read back
as Z3's own expression.

## Uniqueness

`solveUnique(x, y)` solves, then blocks the values it found for the listed terms and solves again. The answer is

- `Unique(model)` when there is no other solution,
- `Ambiguous(first, second)` with both models when there is one,
- `Undecided(model, reason)` when the second check gave up, and
- `Unsat` or `Unknown`, which come from the first check.

Uniqueness is always relative to the listed terms, which may be any terms, for instance a sum such as `x + y`. For
an optimum, pin the objective to its optimal value on a plain solver and ask there.

Vectors are listed like terms, `solveUnique(v, w)`, and so are lists of terms, `solveUnique(xs, ys)`: the answer is
then about every coordinate and every term in them. One call takes terms, vectors or lists, and a mix goes through
`terms`: a vector together with a single term is `solveUnique(v.terms + t)`, and every point of a map of vectors is
`solveUnique(points.values.flatMap { it.terms })`. Lists that hold no term at all throw `IllegalArgumentException`.

`modelOrThrow()` on the answer is the short form when only `Unique` will do, as in
`s.solveUnique(v).modelOrThrow()[v]`. It throws `NoModelException` for `Unsat` and `Unknown`, as it does after
`solve()`, and `NotUniqueException` for `Ambiguous` and `Undecided`. For an `Ambiguous` the message names the listed
terms that differ, five of them at most, each with its two values, and it never prints a model:

```
The solution is not unique: 1 of the 2 terms asked about differs between two solutions.
  p_1 = 1 or 1/2
```

A term is named when Z3 can tell that its two values differ: it cannot for a term that it leaves unevaluated, such as
the `floor` of an irrational value. A long term or value is cut short, and where that hides what tells the two values
apart, the line says so.

`solutions(x, y, limit = 5)` returns a list of at most `limit` models that differ in the listed terms, which may be
vectors or lists as well; a list shorter than `limit` is complete, and a check that answers unknown throws
`IncompleteEnumerationException`, which carries the models found so far.

Proving that no other solution exists can be far slower than finding one, above all in nonlinear integer arithmetic.
The point that meets three moving points (`interceptor` in the examples) is `Unique` in a fraction of a second when
the coordinates have one or two digits. With large coordinates Z3 still finds the point in a second or two, but the
second check has not been seen to finish, and the answer was `Undecided`. These are the times of a quiet machine: on a
busy one the first check has taken minutes. The `timeout` argument applies to each check and is best effort like every
timeout: on that instance the second check stopped a minute or more after its 30-second timeout.

## Bit-vectors

Width and signedness are in the type. `int8`, `int16`, `int32` and `int64` read back as `Byte`, `Short`, `Int` and
`Long`, `uint8` to `uint64` as `UByte` to `ULong`, and `sbits(width)` and `ubits(width)` give any other width and read
back as `BigInteger`. `lt le gt ge`, `/`, `%` and `shr` follow the signedness of the type, as Kotlin's own do.

A literal goes on the right and has the Kotlin type of the sort (`b + 3` for an `int8`, `u + 3u` for a `uint8`), so
`b + 300` does not compile; a literal cannot stand on the left, so write `int64.of(3) - x`. On `sbits`/`ubits` terms a
literal is any signed Kotlin integer or a `BigInteger` (`w + 3`, not `w + 3u`), and its range is checked when the line
runs.

Mixing widths or signedness in an operator or a comparison does not compile for the eight standard sorts. Where the
compiler cannot see a mismatch, the library throws `IllegalArgumentException` on the line that makes it:

- in operators and comparisons on `sbits`/`ubits` terms, which all have one static type,
- in `ite`, `equal` and `distinct`, and
- in the index, element and argument slots of arrays and functions.

That check sees the signedness of a bit-vector in a slot. Signedness is not tracked inside an array sort: an array of
`sbits(8)` and an array of `ubits(8)` are one sort to the library, so one is accepted where the other is expected and
its elements then read back with the other signedness.

`toSigned()` and `toUnsigned()` reinterpret the same bits. `extract(high, low)`, `concat`, `zeroExtend` and
`signExtend` change the width and return `sbits`/`ubits` terms, `extract` rejects bit positions outside the term, and
`convertTo(sort)` is the checked way back to a standard sort.

Terms wrap at their width and use Kotlin's operator names, but they are not Kotlin's integers, in three ways:

- `int8` and `int16` are not promoted to `Int`: `b + b` is still 8 bits wide and wraps there.
- Division by zero does not throw but has SMT-LIB's defined value: `x / 0u` is 255 for a `uint8`, `x / 0` is -1 for a
  non-negative `int8`, and `x % 0` is `x`.
- A constant shift count outside `0 until width` throws `IllegalArgumentException` where Kotlin would use its low
  bits, and a symbolic count follows SMT-LIB, where a count of the width or more shifts every bit out.

## Lifetime

`z3 { }` opens a Z3 context and closes it when the block ends, and every term, model and engine made inside belongs to
that context. So read results inside the block and return plain Kotlin values from it, as `fewestHires` above returns
an `Int`.

A test function is the exception: give it a block body, `@Test fun x() { z3 { .. } }`. Written as
`@Test fun x() = z3 { .. }` it returns whatever the block ends in, and JUnit silently skips a test function that
returns a value.

A term, model or engine that is used after its block throws Z3's `Context closed`, a term or a vector that an
operator combines with one of another block throws Z3's `Context mismatch`, and a term that is handed to an engine or
a model of another `Z3` throws `IllegalArgumentException`.

The block is inline, so `return` works inside it. For the same reason, never put `z3 { }` around a `yield` in a
`sequence { }`: a sequence that is abandoned half way never reaches the end of the block, and its context, about 17 MB
that the garbage collector never frees, stays open. The library has no lazy API; `solutions` returns a list.

For a context that lives longer than one block, create a `Z3()` and `close()` it yourself.

A `Z3` is used by one thread at a time. Nothing enforces that, and sharing one between threads crashes the JVM;
independent problems can run in parallel, each in its own `z3 { }`.

## The escape hatch

Everything else in Z3 stays in reach without leaving the library's style. `ctx` is the raw `Context`, and every term,
model and engine has `raw`. A raw expression becomes a typed term through the `wrap` of its sort object, which checks
the sort, the bit width and the context and throws `IllegalArgumentException` when they do not fit.
`sortOf(rawSort)` gives a sort object for a sort the library has no class for, such as strings; its terms have `eq`
and `neq` and read back as the raw model value. Engines take raw constraints with `addRaw`, and
`Z3Solver(this, rawSolver)` adopts a raw solver, for instance one built from a tactic. No name in the library reuses a
class name of `com.microsoft.z3`, so both packages can be star-imported.

```kotlin
val word by sortOf(ctx.stringSort)                              // the library has no string class
s.addRaw(ctx.mkContains(word.raw, ctx.mkString("z3")))          // a raw constraint
s.add(int.wrap(ctx.mkLength(word.raw)) eq 8)                    // a raw result, used like any Int term
val text = s.solve().modelOrThrow()[word].string                // a raw value, read with Z3's own accessor
val nl = Z3Solver(this, ctx.mkTactic("qfnra-nlsat").solver)     // a raw solver, adopted
```

## Licence

The [MIT licence](LICENSE).
