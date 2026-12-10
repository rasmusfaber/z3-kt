package xyz.faber.z3

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals

class BitVecTruthTableTest {
    @Test fun `operators agree with Kotlin on a grid, signed and unsigned`() {
        z3 {
            val m = emptyModel()
            val grid = listOf(-128, -7, -1, 0, 1, 7, 127)
            fun wrap12(v: Int) = BigInteger.valueOf((v shl 20 shr 20).toLong())   // the value as a signed 12-bit number
            // A literal operand becomes a term and goes to the operator on two terms, so each row reads that operator too.
            for (a in grid) for (b in grid) {
                val p = int8.of(a.toByte()); val bb = b.toByte()               // a literal of the sort's own Kotlin type
                assertEquals((a + b).toByte(), m[p + bb]); assertEquals((a - b).toByte(), m[p - bb]); assertEquals((a * b).toByte(), m[p * bb])
                assertEquals((-a).toByte(), m[-p]); assertEquals(a.inv().toByte(), m[p.inv()])
                assertEquals((a and b).toByte(), m[p and bb]); assertEquals((a or b).toByte(), m[p or bb]); assertEquals((a xor b).toByte(), m[p xor bb])
                assertEquals(a < b, m[p lt bb]); assertEquals(a <= b, m[p le bb]); assertEquals(a > b, m[p gt bb]); assertEquals(a >= b, m[p ge bb])
                assertEquals(a == b, m[p eq bb]); assertEquals(a != b, m[p neq bb])
                val w = sbits(12).lit(a)                                       // an odd width, where a literal is any Kotlin integer
                assertEquals(wrap12(a + b), m[w + b]); assertEquals(wrap12(a - b), m[w - b]); assertEquals(wrap12(a * b), m[w * b])
                assertEquals(wrap12(a and b), m[w and b]); assertEquals(wrap12(a or b), m[w or b]); assertEquals(wrap12(a xor b), m[w xor b])
                assertEquals(a < b, m[w lt b]); assertEquals(a <= b, m[w le b]); assertEquals(a > b, m[w gt b]); assertEquals(a >= b, m[w ge b])
                assertEquals(a == b, m[w eq b]); assertEquals(a != b, m[w neq b])
                val ua = a.toLong().toULong(); val ub = b.toLong().toULong()   // the same bits, unsigned
                val u = uint64.of(ua); val v = uint64.of(ub)
                assertEquals(ua < ub, m[u lt v]); assertEquals(ua <= ub, m[u le v]); assertEquals(ua > ub, m[u gt v]); assertEquals(ua >= ub, m[u ge v])
                if (b != 0) {
                    assertEquals((a / b).toByte(), m[p / bb]); assertEquals((a % b).toByte(), m[p % bb])       // -128 / -1 wraps to -128
                    assertEquals(wrap12(a / b), m[w / b]); assertEquals(wrap12(a % b), m[w % b])
                    assertEquals(ua / ub, m[u / v]); assertEquals(ua % ub, m[u % v])
                }
            }
            for (a in listOf(Int.MIN_VALUE, -8, -1, 0, 1, 8, Int.MAX_VALUE)) for (n in listOf(0, 1, 7, 31)) {
                val t = int32.of(a)
                assertEquals(a shl n, m[t shl n]); assertEquals(a shr n, m[t shr n]); assertEquals(a ushr n, m[t ushr n])
                assertEquals(a.toUInt() shr n, m[uint32.of(a.toUInt()) shr n])
            }
        }
    }
}
