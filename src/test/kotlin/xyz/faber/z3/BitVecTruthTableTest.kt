package xyz.faber.z3

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals

class BitVecTruthTableTest {
    @Test fun `signed and unsigned operators agree with Kotlin on a grid`() {
        z3 {
            val m = emptyModel()
            val grid = listOf(-128, -7, -1, 0, 1, 7, 127)
            for (a in grid) for (b in grid) {
                val p = int8.of(a.toByte()); val q = int8.of(b.toByte())
                assertEquals((a + b).toByte(), m[p + q]); assertEquals((a - b).toByte(), m[p - q]); assertEquals((a * b).toByte(), m[p * q])
                assertEquals((a + b).toByte(), m[p + b.toByte()])
                assertEquals((-a).toByte(), m[-p]); assertEquals(a.inv().toByte(), m[p.inv()])
                assertEquals((a and b).toByte(), m[p and q]); assertEquals((a or b).toByte(), m[p or q]); assertEquals((a xor b).toByte(), m[p xor q])
                assertEquals(a < b, m[p lt q]); assertEquals(a <= b, m[p le q]); assertEquals(a > b, m[p gt q]); assertEquals(a >= b, m[p ge q])
                assertEquals(a < b, m[p lt b.toByte()]); assertEquals(a == b, m[p eq q]); assertEquals(a != b, m[p neq q])
                val ua = a.toLong().toULong(); val ub = b.toLong().toULong()
                val u = uint64.of(ua); val w = uint64.of(ub)
                assertEquals(ua + ub, m[u + w]); assertEquals(ua * ub, m[u * w])
                assertEquals(ua < ub, m[u lt w]); assertEquals(ua <= ub, m[u le w]); assertEquals(ua > ub, m[u gt w]); assertEquals(ua >= ub, m[u ge w])
                if (b != 0) {
                    assertEquals((a / b).toByte(), m[p / q]); assertEquals((a % b).toByte(), m[p % q])       // -128 / -1 wraps to -128
                    assertEquals(ua / ub, m[u / w]); assertEquals(ua % ub, m[u % w])
                }
            }
            for (a in listOf(Int.MIN_VALUE, -8, -1, 0, 1, 8, Int.MAX_VALUE)) for (n in listOf(0, 1, 7, 31)) {
                val t = int32.of(a); val ut = uint32.of(a.toUInt())
                assertEquals(a shl n, m[t shl n]); assertEquals(a shr n, m[t shr n]); assertEquals(a ushr n, m[t ushr n])
                assertEquals(a.toUInt() shr n, m[ut shr n]); assertEquals(a shl n, m[t shl int32.of(n)])
                assertEquals(a shr n, m[t shr int32.of(n)]); assertEquals(a ushr n, m[t ushr int32.of(n)])
            }
        }
    }

    @Test fun `literal operands and odd widths agree with Kotlin`() {
        z3 {
            val m = emptyModel()
            val grid = listOf(-128, -7, -1, 0, 1, 7, 127)
            fun wrap12(v: Int) = BigInteger.valueOf((v shl 20 shr 20).toLong())   // the value as a signed 12-bit number
            for (a in grid) for (b in grid) {
                val p = int8.of(a.toByte()); val bb = b.toByte()
                assertEquals((a - b).toByte(), m[p - bb]); assertEquals((a * b).toByte(), m[p * bb])
                assertEquals((a and b).toByte(), m[p and bb]); assertEquals((a or b).toByte(), m[p or bb]); assertEquals((a xor b).toByte(), m[p xor bb])
                assertEquals(a == b, m[p eq bb]); assertEquals(a != b, m[p neq bb])
                assertEquals(a <= b, m[p le bb]); assertEquals(a > b, m[p gt bb]); assertEquals(a >= b, m[p ge bb])
                val w = sbits(12).lit(a)
                assertEquals(wrap12(a + b), m[w + b]); assertEquals(wrap12(a - b), m[w - b]); assertEquals(wrap12(a * b), m[w * b])
                assertEquals(wrap12(a and b), m[w and b]); assertEquals(wrap12(a or b), m[w or b]); assertEquals(wrap12(a xor b), m[w xor b])
                assertEquals(a == b, m[w eq b]); assertEquals(a != b, m[w neq b])
                assertEquals(a < b, m[w lt b]); assertEquals(a <= b, m[w le b]); assertEquals(a > b, m[w gt b]); assertEquals(a >= b, m[w ge b])
                if (b != 0) {
                    assertEquals((a / b).toByte(), m[p / bb]); assertEquals((a % b).toByte(), m[p % bb])
                    assertEquals(wrap12(a / b), m[w / b]); assertEquals(wrap12(a % b), m[w % b])
                }
            }
        }
    }
}
