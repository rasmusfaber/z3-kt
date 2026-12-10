package xyz.faber.z3

import com.microsoft.z3.Status

/** The model of an empty solver: evaluates closed terms, so operators can be tested without an engine. */
internal fun Z3.emptyModel(): Z3Model {
    val solver = ctx.mkSolver()
    check(solver.check() == Status.SATISFIABLE)
    return Z3Model(this, solver.model)
}

/** Pigeonhole: [pigeons] pigeons into pigeons - 1 holes, pairwise encoding. Unsatisfiable and slow to refute. */
internal fun Z3.hardUnsat(pigeons: Int = 12): BoolTerm {
    val at = List(pigeons) { List(pigeons - 1) { bool.fresh("ph") } }
    val everyPigeonSits = at.map { anyOf(it) }
    val noHoleShared = (0 until pigeons - 1).flatMap { h ->
        (0 until pigeons).flatMap { i -> (i + 1 until pigeons).map { j -> anyOf(!at[i][h], !at[j][h]) } }
    }
    return allOf(everyPigeonSits + noHoleShared)
}

/**
 * The rota that ProgramsTest staffs: `rotaPatterns[p]` lists the days, 0 to 4, that shift pattern p covers, and day d
 * needs exactly `rotaNeed[d]` people. Everyone hired works one pattern.
 */
internal val rotaPatterns = listOf(listOf(0, 1, 2), listOf(2, 3, 4), listOf(0, 4), listOf(1, 3), listOf(2), listOf(3, 4))
internal val rotaNeed = listOf(2, 2, 4, 5, 5)

/** Every way to staff a rota: the number of people on each pattern, each tried from 0 to the largest need. */
internal fun staffings(patterns: List<List<Int>>, need: List<Int>): List<List<Int>> {
    val counts = 0..need.max()
    return patterns.fold(listOf(emptyList<Int>())) { partial, _ -> partial.flatMap { hired -> counts.map { hired + it } } }
        .filter { hired -> need.withIndex().all { (day, people) -> hired.filterIndexed { p, _ -> day in patterns[p] }.sum() == people } }
}
