// Helpers as a user of the library would write them in a file of their own, outside any z3 { } block.
package xyz.faber.z3.examples

import xyz.faber.z3.IntTerm
import xyz.faber.z3.Symbolic
import xyz.faber.z3.Z3
import xyz.faber.z3.Z3Model
import xyz.faber.z3.abs

data class Point(val x: Int, val y: Int)

data class SymPoint(val x: IntTerm, val y: IntTerm) : Symbolic<Point> {
    override fun read(model: Z3Model) = Point(model.int(x), model.int(y))
}

/** Declares variables, so it takes the Z3 as its receiver. */
fun Z3.symPoint(name: String): SymPoint = SymPoint(int("${name}_x"), int("${name}_y"))

/** Only combines terms, so it is an ordinary function. */
fun manhattan(a: SymPoint, b: SymPoint): IntTerm = abs(a.x - b.x) + abs(a.y - b.y)
