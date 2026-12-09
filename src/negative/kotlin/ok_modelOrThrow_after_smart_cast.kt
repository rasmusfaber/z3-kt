// EXPECT-OK
// Unsat and Unknown are an Outcome and a UniqueOutcome at once: modelOrThrow must not be ambiguous where the compiler knows both.
import xyz.faber.z3.*

fun inWhen(s: Z3Solver, x: IntTerm): Z3Model? = when (val r = s.solveUnique(x)) {
    is Unique -> r.model
    is Unsat, is Unknown -> r.modelOrThrow()
    is Ambiguous, is Undecided -> null
}

fun afterIs(o: OptOutcome): Z3Model? = if (o is UniqueOutcome) o.modelOrThrow() else null
