@file:MustUseReturnValues

package xyz.faber.z3

// What the compiler prints for each mistake a @Deprecated(level = ERROR) declaration catches.
// src/negative/kotlin/add_host_eq.kt matches on a fragment of HOST_BOOLEAN: change the two together.

internal const val HOST_BOOLEAN =
    "That is a Kotlin Boolean: `==`, `<`, `in`, `&&` are decided right now, they do not build constraints. " +
        "Write a eq b, a neq b, a lt b, x inRange 1..9, allOf(a, b)."

internal const val NO_ORDER =
    "`<` `<=` `>` `>=` must return a Kotlin Boolean, so they cannot build a constraint. " +
        "Write a lt b, a le b, a gt b, a ge b."

internal const val NO_DIV =
    "Int terms have no / or %: Z3's division is Euclidean (-7 div 2 = -4), Kotlin's truncates (-3). " +
        "Say which: a.ediv(b) and a.emod(b), or a.tdiv(b) and a.trem(b)."

internal const val NO_DOUBLE =
    "A Double or Float is not an exact number, so it cannot be an operand of an Int or Real term. " +
        "On a Real term write r / 3, or BigDecimal(\"0.1\") built from a string; on an Int term use a whole number."

internal const val NO_DOUBLE_ON_VEC =
    "A Double or Float is not an exact number, so it cannot scale a vector. " +
        "Multiply the other side instead, as in mid * 2 eq a + b, or on a Real vector write v * BigDecimal(\"0.5\") " +
        "built from a string: a vector has no division."

internal const val ONLY_AND =
    "`and` is the only infix connective: all infix functions share ONE precedence, " +
        "so `a or b and c` would silently mean `(a or b) and c`. Write anyOf(a, b)."

internal const val BOOL_EQ =
    "eq on booleans mis-parses in chains: `a eq b and c eq d` is `((a eq b) and c) eq d`. Write a.iff(b)."

internal const val NOT_INFIX =
    "is a method, not infix: all infix functions share ONE precedence with `and`. Write"

internal const val NEEDS_PARENTHESES =
    "A comparison binds no tighter than `and`: `x gt 0 and y gt 0` is `((x gt 0) and y) gt 0`. " +
        "Write (x gt 0) and (y gt 0), or allOf(x gt 0, y gt 0)."
