// EXPECT-ERROR: actual type is 'IntTerm', but 'TermVec<*, *>' was expected
// One call takes terms, vectors or lists; a vector together with a term is solveUnique(v.terms + t).
import xyz.faber.z3.*

fun case(s: Z3Solver, v: IntVec, t: IntTerm) = s.solveUnique(v, t)
