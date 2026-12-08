package xyz.faber.z3

import java.math.BigDecimal
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BitVecTest {
    @Test fun `values with the top bit set read back exactly`() {
        z3 {
            val m = emptyModel()
            assertEquals(Long.MIN_VALUE, m[int64.of(Long.MIN_VALUE)]); assertEquals(-1L, m[int64.of(-1)])
            assertEquals(ULong.MAX_VALUE, m[uint64.of(ULong.MAX_VALUE)]); assertEquals((-1).toByte(), m[int8.of(-1)])
        }
    }

    @Test fun `division by zero gives SMT-LIB's value instead of throwing`() {
        z3 {
            val m = emptyModel()
            assertEquals((-1).toByte(), m[int8.of(7) / 0]); assertEquals(1.toByte(), m[int8.of(-7) / 0]); assertEquals(7.toByte(), m[int8.of(7) % 0])
            assertEquals(255.toUByte(), m[uint8.of(7u) / 0u]); assertEquals(7.toUByte(), m[uint8.of(7u) % 0u])
        }
    }

    @Test fun `reinterpreting and resizing`() {
        z3 {
            val m = emptyModel()
            assertEquals(255.toUByte(), m[int8.of(-1).toUnsigned()]); assertEquals((-56).toByte(), m[uint8.of(200u).toSigned()])
            val h = int16.of(0x1234)
            assertEquals(BigInteger.valueOf(0x12), m[h.extract(15, 8)]); assertEquals(8, h.extract(15, 8).sort.width)
            assertEquals(BigInteger.valueOf(0x123456), m[h.concat(uint8.of(0x56u))])
            assertEquals(BigInteger.valueOf(255), m[int8.of(-1).zeroExtend(8)])
            assertEquals(BigInteger.valueOf(-1), m[int8.of(-1).signExtend(8)])
            assertEquals(BigInteger.valueOf(65535), m[uint8.of(255u).signExtend(8)])
            assertEquals(0x1234.toShort(), m[h.extract(15, 0).convertTo(int16)])
            assertFailsWith<IllegalArgumentException> { h.convertTo(int8) }
            assertFailsWith<IllegalArgumentException> { int64.wrap(ctx.mkBV(1, 32)) }   // wrap checks the width
        }
    }

    @Test fun `extract rejects bit positions outside the term`() {
        z3 {
            val h = int16("h")
            assertFailsWith<IllegalArgumentException> { h.extract(3, -1) }   // raw Z3 accepts this and builds a 5-bit term
            assertFailsWith<IllegalArgumentException> { h.extract(16, 0) }; assertFailsWith<IllegalArgumentException> { h.extract(3, 5) }
            assertEquals(1, h.extract(0, 0).sort.width)
        }
    }

    @Test fun `odd-width terms are reinterpreted too`() {
        z3 {
            val m = emptyModel()
            assertEquals(BigInteger.valueOf(-1), m[ubits(12).lit(4095).toSigned()])
            assertEquals(BigInteger.valueOf(4095), m[sbits(12).lit(-1).toUnsigned()])
        }
    }

    @Test fun `literals and shift counts are range checked`() {
        z3 {
            val m = emptyModel()
            assertEquals(5.toByte(), m[int8.lit(5)]); assertFailsWith<IllegalArgumentException> { int8.lit(300) }
            assertEquals(BigInteger.valueOf(5), m[sbits(12).lit(4) + 1])
            assertEquals(BigInteger.valueOf(-1), m[sbits(12).lit(-1)]); assertEquals(BigInteger.valueOf(4095), m[ubits(12).lit(4095)])
            val w = sbits(12)("w"); val uw = ubits(12)("uw")
            assertFailsWith<IllegalArgumentException> { w + 5000 }          // 12 signed bits hold -2048..2047
            assertFailsWith<IllegalArgumentException> { uw + (-1) }
            assertFailsWith<IllegalArgumentException> { w + 1.5 }
            val s = int8("s")
            assertFailsWith<IllegalArgumentException> { s shl 8 }; assertFailsWith<IllegalArgumentException> { s shl -1 }
        }
    }

    @Test fun `width and signedness of odd-width terms are checked when the line runs`() {
        z3 {
            val w = sbits(12)("w"); val uw = ubits(12)("uw")
            assertFailsWith<IllegalArgumentException> { w + uw }
            assertFailsWith<IllegalArgumentException> { w lt uw }
            assertFailsWith<IllegalArgumentException> { w + sbits(13)("v") }
            assertEquals(BigInteger.valueOf(3), emptyModel()[sbits(12).lit(1) + sbits(12).lit(2)])   // two sort objects, same sort
        }
    }

    @Test fun `the 16-bit sorts have their own width and signedness`() {
        z3 {
            val m = emptyModel()
            assertEquals((-1).toShort(), m[int16.of(-1)]); assertEquals(true, m[int16.of(-1) lt 0]); assertEquals(16, int16.width)
            assertEquals(65535.toUShort(), m[uint16.of(65535u)]); assertEquals(true, m[uint16.of(65535u) gt 0u]); assertEquals(16, uint16.width)
        }
    }

    @Test fun `lit takes every exact integer type and its range check is exact at both ends`() {
        z3 {
            val m = emptyModel()
            assertEquals(1L shl 40, m[int64.lit(1L shl 40)]); assertFailsWith<IllegalArgumentException> { int32.lit(1L shl 40) }
            assertEquals(BigInteger.TWO.pow(90), m[sbits(100).lit(BigInteger.TWO.pow(90))])
            assertEquals(BigInteger.valueOf(3), m[sbits(12).lit(BigDecimal("3.0"))]); assertFailsWith<IllegalArgumentException> { sbits(12).lit(BigDecimal("3.5")) }
            assertEquals(127.toByte(), m[int8.lit(127)]); assertEquals((-128).toByte(), m[int8.lit(-128)]); assertEquals(255.toUByte(), m[uint8.lit(255)])
            assertFailsWith<IllegalArgumentException> { int8.lit(128) }; assertFailsWith<IllegalArgumentException> { int8.lit(-129) }
            assertFailsWith<IllegalArgumentException> { uint8.lit(256) }; assertFailsWith<IllegalArgumentException> { uint8.lit(-1) }
        }
    }

    @Test fun `every constant shift checks its count`() {
        z3 {
            val s = int8("s")
            for (count in listOf(-1, 8)) {
                assertFailsWith<IllegalArgumentException> { s ushr count }; assertFailsWith<IllegalArgumentException> { s shr count }
            }
            assertEquals(1.toByte(), emptyModel()[int8.of(-128) ushr 7]); assertEquals((-1).toByte(), emptyModel()[int8.of(-128) shr 7])
        }
    }

    @Test fun `reinterpreting an odd-width term keeps its width`() {
        z3 {
            assertEquals(12, sbits(12).lit(-1).toUnsigned().sort.width); assertEquals(12, ubits(12).lit(4095).toSigned().sort.width)
        }
    }

    @Test fun `lit reads a BigDecimal in scientific notation, and its range check holds at 64 unsigned bits`() {
        z3 {
            val m = emptyModel()
            assertEquals(30.toByte(), m[int8.lit(BigDecimal("3E+1"))])           // a whole number, though its scale is not 0
            assertEquals(ULong.MAX_VALUE, m[uint64.lit(BigInteger("18446744073709551615"))])
            assertFailsWith<IllegalArgumentException> { uint64.lit(BigInteger("18446744073709551616")) }
        }
    }
}
