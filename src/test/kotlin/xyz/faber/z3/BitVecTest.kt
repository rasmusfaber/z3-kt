package xyz.faber.z3

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BitVecTest {
    @Test fun `resizing keeps the signedness of the term, and the way back checks the width`() {
        z3 {
            val m = emptyModel()
            val h = int16.of(0x1234)
            assertEquals(0x12.toByte(), m[h.extract(15, 8).convertTo(int8)])
            assertEquals(BigInteger.valueOf(0x123456), m[h.concat(uint8.of(0x56u))])
            assertEquals(BigInteger.valueOf(255), m[int8.of(-1).zeroExtend(8)])
            assertEquals(BigInteger.valueOf(-1), m[int8.of(-1).signExtend(8)])
            assertEquals(BigInteger.valueOf(65535), m[uint8.of(255u).signExtend(8)])
            assertFailsWith<IllegalArgumentException> { h.convertTo(int8) }
            assertFailsWith<IllegalArgumentException> { h.extract(3, -1) }   // raw Z3 accepts this and builds a 5-bit term
            // On sbits/ubits terms the compiler cannot tell the two reinterpretations apart.
            assertEquals(BigInteger.valueOf(-1), m[ubits(12).lit(4095).toSigned()])
            assertEquals(BigInteger.valueOf(4095), m[sbits(12).lit(-1).toUnsigned()])
        }
    }

    @Test fun `what the compiler cannot see is checked when the line runs`() {
        z3 {
            assertFailsWith<IllegalArgumentException> { int8.lit(128) }; assertFailsWith<IllegalArgumentException> { uint8.lit(-1) }   // would wrap
            assertFailsWith<IllegalArgumentException> { int8("s") shl 8 }       // SMT-LIB shifts every bit out where Kotlin takes the count's low bits
            val w = sbits(12)("w")
            assertFailsWith<IllegalArgumentException> { w + 1.5 }
            assertFailsWith<IllegalArgumentException> { w lt ubits(12)("uw") }   // Z3 knows nothing of signedness
        }
    }

    @Test fun `the 16-bit sorts have their own width and signedness`() {
        z3 {
            val m = emptyModel()
            assertEquals((-1).toShort(), m[int16.of(-1)]); assertEquals(true, m[int16.of(-1) lt 0]); assertEquals(16, int16.width)
            assertEquals(65535.toUShort(), m[uint16.of(65535u)]); assertEquals(true, m[uint16.of(65535u) gt 0u]); assertEquals(16, uint16.width)
            assertEquals(32, uint32.width)                                      // a uint32 reads back through toUInt(), which hides bits above 32
        }
    }
}
