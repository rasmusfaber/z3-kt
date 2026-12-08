// EXPECT-ERROR: actual type is 'Size', but 'Colour' was expected
// A literal operand of an enum term has that enum type.
import xyz.faber.z3.*

enum class Colour { RED, GREEN }
enum class Size { SMALL, LARGE }

fun case(c: EnumTerm<Colour>) = c eq Size.SMALL
