// EXPECT-WARNING: Unused return value of 'gt'
// A constraint built and not added; no other case has the plain form of this warning. It is the last line of a z3
// block, so the case also holds z3 to passing its block's result on (returnsResultOf): were z3 marked
// @IgnorableReturnValue instead, the line would be dropped without a word.
import xyz.faber.z3.*

fun case() {
    z3 { val x by int; x gt 1 }
}
