// EXPECT-ERROR: actual type is 'BoolTerm', but 'Boolean' was expected
// No library function is named require: a term passed to the stdlib one is a type error.
import xyz.faber.z3.*

fun case(x: IntTerm) {
    require(x gt 0)
}
