// EXPECT-WARNING: This extension is shadowed by a member: 'fun modelOrThrow(): Z3Model'
// A modelOrThrow of the user's own for UniqueOutcome is no longer called: the library's member is, and the compiler says so.
import xyz.faber.z3.*

fun UniqueOutcome.modelOrThrow(): Z3Model = (this as Unique).model
