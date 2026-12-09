// EXPECT-OK
// A reference to solveUnique or solutions is the form that takes terms, with or without a type to go by.
import xyz.faber.z3.*

fun bound(s: Z3Solver): (Term<*>) -> UniqueOutcome = s::solveUnique
fun unbound(): (Z3Solver, Term<*>) -> UniqueOutcome = Z3Solver::solveUnique
fun untyped(s: Z3Solver) = s::solveUnique
fun untypedSolutions(s: Z3Solver) = s::solutions
