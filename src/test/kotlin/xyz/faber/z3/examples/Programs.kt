// Four small programs, each a complete use of the library on another part of Z3. ProgramsTest runs them, and
// MustNotCompileTest compiles this file as a consumer of the library would, against the public API alone.
package xyz.faber.z3.examples

import xyz.faber.z3.*

data class Vec(val x: Long, val y: Long, val z: Long)

/** A point that moves in a straight line at a constant velocity: at time t it is at start + t * velocity. */
data class Moving(val start: Vec, val velocity: Vec)

// Nonlinear integer arithmetic on a plain solver. One more point is to meet each of the moving points in targets, at
// a whole time that is not negative. Where it starts and how fast it moves are unknown, and so are the meeting times,
// so every equation multiplies two unknowns. Three targets pin the point down.
fun interceptor(targets: List<Moving>): Moving = z3 {
    val s = solver()
    val x by int; val y by int; val z by int
    val vx by int; val vy by int; val vz by int
    for ((i, target) in targets.withIndex()) {
        val t = int("t$i")
        s.add(
            t ge 0,
            x + t * vx eq target.start.x + t * target.velocity.x,
            y + t * vy eq target.start.y + t * target.velocity.y,
            z + t * vz eq target.start.z + t * target.velocity.z,
        )
    }
    val m = s.solve().modelOrThrow()
    Moving(Vec(m.long(x), m.long(y), m.long(z)), Vec(m.long(vx), m.long(vy), m.long(vz)))
}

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

// 64-bit signed bit-vectors on an optimizer. A machine whose registers have names. Each register holds a signed 64-bit
// number that starts at 0 and wraps as a Kotlin Long does. A program is a list of instructions "r = x op y", where r
// is a register, and x and y are registers, whole numbers or the word in, which stands for the next value of the
// input, a digit from 0 to 9. The operators:
//     +  -  *    as on a Kotlin Long, so the result wraps
//     /  %       as on a Kotlin Long, so the quotient is truncated; dividing by 0 stops the machine
//     &  ^       bit by bit: and, exclusive or
//     <          1 when x is less than y, otherwise 0
// The machine's output is what the register called output holds after the last instruction. The result is the
// smallest input, its digits read as one number, for which the machine reaches the end and outputs target, or null
// when no input does.
fun smallestInput(program: List<String>, output: String, target: Long): Long? = z3 {
    val opt = optimizer()
    val zero = int64.of(0); val one = int64.of(1)
    val digits = ArrayList<BvTerm<Long>>()
    val registers = mutableMapOf<String, BvTerm<Long>>()
    fun operand(word: String): BvTerm<Long> =
        if (word == "in") int64.fresh("digit").also { opt.add(it ge 0, it le 9); digits += it }
        else word.toLongOrNull()?.let { int64.of(it) } ?: registers[word] ?: zero
    for (instruction in program) {
        val (register, _, left, operator, right) = instruction.split(' ')
        val x = operand(left); val y = operand(right)
        registers[register] = when (operator) {
            "+" -> x + y
            "-" -> x - y
            "*" -> x * y
            "/" -> { opt.add(y neq 0); x / y }
            "%" -> { opt.add(y neq 0); x % y }
            "&" -> x and y
            "^" -> x xor y
            "<" -> ite(x lt y, one, zero)
            else -> throw IllegalArgumentException("unknown operator $operator")
        }
    }
    require(digits.size <= 18) { "An input of ${digits.size} digits does not fit in 64 signed bits: 18 is the most." }
    opt.add((registers[output] ?: zero) eq target)
    val number = digits.fold(zero) { value, digit -> value * 10 + digit }
    opt.minimize(number)
    opt.solve().modelOrNull()?.let { model -> model[number] }
}

data class Position(val x: Rational, val y: Rational)

/** A point whose coordinates are unknowns. It reads back from a model as a [Position]. */
data class SymPosition(val x: RealTerm, val y: RealTerm) : Symbolic<Position> {
    override fun read(model: Z3Model) = Position(model[x], model[y])
}

/** Something that is known about points in the plane, which have names. */
sealed interface Relation

/** [point] has the coordinates ([x], [y]). */
data class Fixed(val point: String, val x: Int, val y: Int) : Relation

/** [a], [b], [c] and [d] are the corners of a parallelogram, in the order one meets them going round it. */
data class Parallelogram(val a: String, val b: String, val c: String, val d: String) : Relation

/** [point] divides the segment from [from] to [to] in the ratio [m] : [n]. It lies [m] parts from the one end and [n] parts from the other, so 1 : 1 is the midpoint. */
data class Divides(val point: String, val from: String, val to: String, val m: Int, val n: Int) : Relation

// Linear real arithmetic with a class of terms of one's own, and a uniqueness check. The result is the position of
// the point called wanted when the relations allow one position only, and null when they allow several.
fun positionOf(relations: List<Relation>, wanted: String): Position? = z3 {
    val s = solver()
    val points = mutableMapOf<String, SymPosition>()
    fun point(name: String) = points.getOrPut(name) { SymPosition(real("${name}_x"), real("${name}_y")) }
    for (relation in relations) when (relation) {
        is Fixed -> {
            val p = point(relation.point)
            s.add(p.x eq relation.x, p.y eq relation.y)
        }
        is Parallelogram -> {
            val a = point(relation.a); val b = point(relation.b); val c = point(relation.c); val d = point(relation.d)
            s.add(a.x + c.x eq b.x + d.x, a.y + c.y eq b.y + d.y)           // the diagonals cut each other in half
        }
        is Divides -> {
            val p = point(relation.point); val a = point(relation.from); val b = point(relation.to)
            val m = relation.m; val n = relation.n
            s.add(p.x * (m + n) eq a.x * n + b.x * m, p.y * (m + n) eq a.y * n + b.y * m)
        }
    }
    val target = point(wanted)
    when (val r = s.solveUnique(target.x, target.y)) {
        is Unique -> r.model[target]
        is Ambiguous -> null
        is Undecided -> throw IllegalStateException("uniqueness not proven: ${r.reason}")
        is Unsat -> throw IllegalStateException("The relations contradict each other.")
        is Unknown -> throw IllegalStateException("Z3 gave up: ${r.reason}")
    }
}
