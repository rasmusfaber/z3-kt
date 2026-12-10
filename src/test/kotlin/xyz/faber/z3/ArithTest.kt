package xyz.faber.z3

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ArithTest {
    @Test fun `a Double behind a Number is refused when the line runs`() {
        z3 {
            val r by real
            val fraction: Number = 1.5                                       // the compiler sees a Number, not the Double
            assertFailsWith<IllegalArgumentException> { r + fraction }
        }
    }

    @Test fun `a large value is exact both ways, and a read that cannot hold it throws instead of truncating`() {
        z3 {
            val m = emptyModel()
            val big = BigInteger.TWO.pow(100); val third = Rational(big, BigInteger.valueOf(3))
            assertEquals(big, m[int.of(big)]); assertEquals(third, m[real.of(third)])
            assertFailsWith<ArithmeticException> { m.int(int.of(1L shl 40)) }
            assertFailsWith<ArithmeticException> { m.long(int.of(big)) }
        }
    }

    @Test fun `a real value that is not a whole number in range is refused, with the term and the value`() {
        z3 {
            val p = real.list("p", 1)
            val s = solver()
            s.add(p[0] * 2 eq 3)
            val m = s.solve().modelOrThrow()
            assertEquals("p_0 is 3/2, which is not a whole number.", assertFailsWith<ArithmeticException> { m.int(p[0]) }.message)
            assertFailsWith<ArithmeticException> { m[p[0]].toIntExact() }
            assertFailsWith<ArithmeticException> { m.int(real.of(1L shl 31)) }
            assertFailsWith<ArithmeticException> { m.long(real.of(BigInteger.TWO.pow(63))) }
        }
    }
}
