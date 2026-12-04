package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.tools.lookup.school.floorSqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigInteger
import kotlin.random.Random

/** The school tools' whole square root, against the JVM's BigInteger.sqrt() (which Android has only from 13 on). */
class FloorSqrtTest {
    @Test fun smallNumbersMatch() {
        for (i in 0L..20_000L) {
            val n = BigInteger.valueOf(i)
            assertEquals("√$i", n.sqrt(), n.floorSqrt())
        }
    }

    @Test fun squaresAndTheirNeighboursMatch() {
        val random = Random(1)
        repeat(2_000) {
            val r = BigInteger(random.nextInt(1, 400), java.util.Random(random.nextLong()))
            for (n in listOf(r * r - BigInteger.ONE, r * r, r * r + BigInteger.ONE)) {
                if (n.signum() >= 0) assertEquals("√$n", n.sqrt(), n.floorSqrt())
            }
        }
    }

    @Test fun largeNumbersMatch() {
        val random = java.util.Random(2)
        repeat(2_000) {
            val n = BigInteger(random.nextInt(1, 2_000), random)
            assertEquals("√$n", n.sqrt(), n.floorSqrt())
        }
    }

    @Test fun negativesThrowLikeSqrt() {
        assertThrows(ArithmeticException::class.java) { BigInteger.valueOf(-1).floorSqrt() }
    }
}
