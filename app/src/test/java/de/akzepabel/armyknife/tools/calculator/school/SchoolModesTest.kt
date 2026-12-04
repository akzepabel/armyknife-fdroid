package de.akzepabel.armyknife.tools.calculator.school

import de.akzepabel.armyknife.tools.calculator.finance.MarkupState
import de.akzepabel.armyknife.tools.calculator.math.Exact
import de.akzepabel.armyknife.tools.calculator.math.ExactFormat
import de.akzepabel.armyknife.tools.calculator.math.Tok
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import de.akzepabel.armyknife.ui.components.NEXT_KEY
import org.junit.Test
import java.math.BigInteger

class SchoolModesTest {
    private val F = Tok.FRAC
    private val O = Tok.OVER
    private val E = Tok.END
    private val R = Tok.ROOT

    private fun tokens(v: Exact) = ExactFormat.tokens(v)
    private fun values(s: Solution) = (s as Solution.Values).values.map(::tokens)

    @Test fun plusMinusFlipsTheNumberBeingTyped() {
        fun keys(vararg k: Char) = k.fold("") { t, c -> FieldInput.press(t, c) }
        assertEquals("−3", keys('3', '±'))
        assertEquals("3", keys('3', '±', '±'))
        assertEquals("−", keys('±'))
        assertEquals("", keys('±', '±'))
        assertEquals("−35", keys('3', '±', '5'))
        assertEquals("1÷−6", keys('1', '÷', '6', '±'))
        assertEquals("1÷6", keys('1', '÷', '6', '±', '±'))
        assertEquals("2+", keys('2', '+', '±'))
        assertEquals("−0.5", keys('.', '5', '±'))
        // typed after the number, as on a calculator: x² − 3x + 2 = 0
        var eq = EquationState()
        for (c in listOf('1', NEXT_KEY, '3', '±', NEXT_KEY, '2')) eq = eq.press(c)
        assertEquals("−3", eq.texts[1])
        assertEquals(EquationState.quadratic(Exact.ONE, Exact.of(-3L), Exact.of(2L)), eq.solution)
    }

    @Test fun quadraticEquations() {
        assertEquals(listOf("${F}5${O}2$E", "−1"), values(EquationState(texts = listOf("2", "−3", "−5")).solution))
        // Irrational roots stay exact: x² − 2 = 0.
        assertEquals(listOf("${R}2$E", "−${R}2$E"), values(EquationState(texts = listOf("1", "0", "−2")).solution))
        assertEquals(listOf("3"), values(EquationState(texts = listOf("1", "−6", "9")).solution))
        assertEquals(Solution.NoReal, EquationState(texts = listOf("1", "0", "1")).solution)
        assertEquals(listOf("${F}−3${O}2$E".replace("$F−", "−$F")), values(EquationState(texts = listOf("0", "2", "3")).solution))
        assertEquals(Solution.Waiting, EquationState(texts = listOf("1", "", "1")).solution)
    }

    @Test fun linearSystems() {
        // x + y = 3, x − y = 1
        val two = EquationState(EquationKind.Linear2, listOf("1", "1", "3", "1", "−1", "1"))
        assertEquals(listOf("2", "1"), values(two.solution))
        val three = EquationState(EquationKind.Linear3, listOf("1", "1", "1", "6", "0", "2", "5", "−4", "2", "5", "−1", "27"))
        assertEquals(listOf("5", "3", "−2"), values(three.solution))
        val singular = EquationState(EquationKind.Linear3, listOf("1", "2", "3", "1", "2", "4", "6", "2", "3", "6", "9", "3"))
        assertEquals(Solution.NoUnique, singular.solution)
    }

    @Test fun statistics() {
        val s = StatsState(listOf("4", "7", "7", "9", "3", "10", "6")).summary!!
        assertEquals(7, s.n)
        assertEquals("46", tokens(s.sum))
        assertEquals("${F}46${O}7$E", tokens(s.mean))
        assertEquals("7", tokens(s.median))
        assertEquals(2.3212, s.sigma.toDouble(), 1e-4)
        assertEquals(2.5071, s.s!!.toDouble(), 1e-4)
        assertEquals("3", tokens(s.min))
        // Typing and "Next" adds a value.
        val typed = StatsState().press('5').press('N').press('−').press('2').press('N')
        assertEquals(listOf("5", "−2"), typed.values)
    }

    @Test fun binomial() {
        val b = BinomialState()
        assertEquals("${F}319${O}512$E", tokens(b.probability!!))
        assertEquals(0.623046875, b.probability!!.toDouble(), 0.0)
        assertEquals(0.24609375, b.copy(kind = BinomialKind.Exactly).probability!!.toDouble(), 1e-12)
        assertEquals("5", tokens(b.mean!!))
        assertEquals(1.5811, b.sigma!!.toDouble(), 1e-4)
        assertNull(b.copy(texts = listOf("10", "1.5", "5")).probability)
        // p as a sum: a die.
        assertEquals(1.0 / 6, BinomialState(listOf("1", "1÷6", "1"), kind = BinomialKind.Exactly).probability!!.toDouble(), 1e-12)
    }

    @Test fun valueTable() {
        val rows = TableState().rows
        assertEquals(listOf("−1", "0", "1", "2", "3"), rows.map { tokens(it.x) })
        assertEquals(listOf("0", "−3", "−4", "−3", "0"), rows.map { tokens(it.y!!) })
        assertTrue(TableState(texts = listOf("0", "1", "0")).rows.isEmpty())
    }

    @Test fun primes() {
        val p = PrimesState()
        assertEquals(listOf(2 to 3, 3 to 2, 5 to 1), p.factors!!.map { it.first.toInt() to it.second })
        assertEquals(BigInteger.valueOf(24), p.divisors)
        assertEquals(BigInteger.valueOf(12), p.gcd)
        assertEquals(BigInteger.valueOf(840), p.lcm)
        assertEquals(listOf(97 to 1), PrimesState(listOf("97", "1", "1")).factors!!.map { it.first.toInt() to it.second })
    }

    @Test fun statisticsWithCounts() {
        // The board's Notenspiegel: 3 × 1, 7 × 2, 9 × 3, 5 × 4, 2 × 5, 1 × 6.
        var st = StatsState()
        for (k in "1×3N2×7N3×9N4×5N5×2N6N") st = st.press(if (k == 'N') NEXT_KEY else k)
        assertEquals(listOf("1×3", "2×7", "3×9", "4×5", "5×2", "6"), st.values)
        val s = st.summary!!
        assertEquals(27, s.n)
        assertEquals("80", tokens(s.sum))
        assertEquals("3", tokens(s.median))
        assertEquals("2", tokens(s.q1))
        assertEquals("4", tokens(s.q3))
        // Counted values give what typing each one does.
        val flat = StatsState.summarize(listOf(1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3, 3, 3, 3, 4, 4, 4, 4, 4, 5, 5, 6).map { Exact.of(it.toLong()) })!!
        assertEquals(flat.sigma.toDouble(), s.sigma.toDouble(), 1e-12)
        assertEquals(flat.s!!.toDouble(), s.s!!.toDouble(), 1e-12)
        // × needs a value first, takes only one count, and a count of 0 is no entry.
        assertEquals("", StatsState().press('×').input)
        assertEquals("6×", StatsState(input = "6").press('×').press('×').input)
        assertEquals(listOf<String>(), StatsState(input = "6×0").press(NEXT_KEY).values)
        assertEquals("6", StatsState(input = "6×").press('<').input)
    }

    @Test fun quartilesAreMediansOfTheHalves() {
        fun q(vararg v: Int) = StatsState.summarize(v.map { Exact.of(it.toLong()) })!!.let { tokens(it.q1) to tokens(it.q3) }
        assertEquals("2" to "6", q(1, 2, 3, 4, 5, 6, 7))      // odd: the median belongs to neither half
        assertEquals("${F}3${O}2$E" to "${F}7${O}2$E", q(1, 2, 3, 4)) // even
        assertEquals("7" to "7", q(7))
    }

    @Test fun binomialBetween() {
        val b = BinomialState(listOf("20", "0.3", "5", "4", "8"), kind = BinomialKind.Between, active = 4)
        assertEquals("P(4 ≤ X ≤ 8)", b.what)
        assertEquals(0.7796, b.probability!!.toDouble(), 1e-4)
        assertEquals(listOf(0, 1, 3, 4), b.shown)
        assertEquals(0, b.press(NEXT_KEY).active)
        assertEquals("a", b.tag(4)); assertEquals("b", b.tag(8)); assertNull(b.tag(5))
        // A tapped bar moves the nearer end; past b it moves b.
        assertEquals(listOf("3", "8"), b.tapBar(3).texts.subList(3, 5))
        assertEquals(listOf("4", "7"), b.tapBar(7).texts.subList(3, 5))
        assertEquals(listOf("4", "12"), b.tapBar(12).texts.subList(3, 5))
        // Switching kinds keeps the typing in a field that shows.
        assertEquals(2, b.withKind(BinomialKind.AtMost).active)
        assertEquals("P(X ≤ 5)", b.withKind(BinomialKind.AtMost).what)
    }

    @Test fun tableWithGAndGraph() {
        var t = TableState().copy(active = TableState.EDIT_F)
        assertTrue(t.keysShown)
        t = t.addG()
        assertTrue(t.editingG)
        t = t.withFunction("x−1")
        assertEquals("x−1", t.g)
        assertEquals(listOf("−2", "−1", "0", "1", "2"), t.rows.map { tokens(it.gy!!) })
        // Next: f → g → fields; in the graph the keys fold away once nothing is typed.
        assertEquals(TableState.EDIT_G, t.copy(active = TableState.EDIT_F).next().active)
        assertEquals(0, t.next().active)
        val graph = t.copy(view = TableView.Graph, active = 0)
        assertTrue(!graph.keysShown)
        assertTrue(graph.copy(active = TableState.EDIT_F).keysShown)
        assertNull(t.removeG().g)
    }

    @Test fun graphFindsZerosTurningPointsAndCrossings() {
        val f = "x${Tok.POW}2${Tok.END}−2x−3"
        val ff = { x: Double -> GraphMath.eval(f, x, true) }
        val s = GraphMath.sample(ff, -3.0, 5.0, 400)
        val turning = GraphMath.turningPoints(ff, s)
        assertEquals(1, turning.size)
        assertEquals(GraphMath.Kind.Min, turning[0].kind)
        assertEquals(1.0, turning[0].x, 1e-6); assertEquals(-4.0, turning[0].y, 1e-9)
        assertEquals(listOf(-1.0, 3.0), GraphMath.zeros(ff, s, turning).map { GraphMath.round(it.x).toDouble() })
        // x² − 2x − 3 = x − 1 at (3 ± √17) / 2.
        val c = GraphMath.crossings(ff, { GraphMath.eval("x−1", it, true) }, -3.0, 5.0, 400)
        assertEquals(2, c.size)
        assertEquals((3 - Math.sqrt(17.0)) / 2, c[0].x, 1e-9)
        assertEquals((3 + Math.sqrt(17.0)) / 2, c[1].x, 1e-9)
        assertEquals(c[1].x - 1, c[1].y, 1e-9)
        // x² touches 0 at its low point: one zero, found without a sign change.
        val sq = { x: Double -> GraphMath.eval("x${Tok.POW}2${Tok.END}", x, true) }
        val ss = GraphMath.sample(sq, -2.0, 2.0, 401)
        assertEquals(1, GraphMath.zeros(sq, ss, GraphMath.turningPoints(sq, ss)).size)
        // 1 ÷ x changes sign at its pole: no zero, no turning point.
        val inv = { x: Double -> GraphMath.eval("1÷x", x, true) }
        val si = GraphMath.sample(inv, -3.0, 3.0, 400)
        assertTrue(GraphMath.zeros(inv, si, GraphMath.turningPoints(inv, si)).isEmpty())
        assertTrue(GraphMath.turningPoints(inv, si).isEmpty())
        assertEquals(1.0, GraphMath.niceStep(8.0), 0.0)
        assertEquals(0.5, GraphMath.niceStep(3.0), 0.0)
        assertEquals("0", GraphMath.round(-1e-13).toPlainString())
    }

    @Test fun markupAndMargin() {
        val m = MarkupState(texts = listOf("80", "100"))
        assertEquals("25", tokens(m.markup!!))
        assertEquals("20", tokens(m.margin!!))
    }
}
