package de.akzepabel.armyknife.tools.calculator.finance

import de.akzepabel.armyknife.ui.components.NEXT_KEY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InterestStateTest {
    private val saving = InterestState(start = "5000", monthly = "100", rate = "3.5", years = "10")
    private val loan = InterestState(kind = InterestKind.Borrow, amount = "15000", rate = "3.5", years = "10")

    @Test fun savingWithInterestAddedMonthly() {
        assertEquals(17000.0, saving.paidIn, 1e-9)
        assertEquals(21434.98, saving.balance, 0.01)
        assertEquals(4434.98, saving.earned, 0.01)
    }

    @Test fun savingWithInterestAddedOnceAYear() {
        assertEquals(21356.49, saving.copy(yearly = true).balance, 0.01)
        // Without monthly payments it is plain compound interest.
        assertEquals(5000 * Math.pow(1.035, 10.0), saving.copy(monthly = "", yearly = true).balance, 1e-6)
    }

    @Test fun noInterestKeepsWhatWasPaidIn() {
        assertEquals(17000.0, saving.copy(rate = "0").balance, 1e-9)
        assertEquals(17000.0, saving.copy(rate = "0", yearly = true).balance, 1e-9)
    }

    @Test fun loanInstalments() {
        assertEquals(148.33, loan.instalment!!, 0.005)
        assertEquals(147.94, loan.copy(yearly = true).instalment!!, 0.005)
        assertEquals(loan.instalment!! * 120 - 15000, loan.interestOwed!!, 1e-6)
    }

    @Test fun interestFreeLoanSplitsEvenly() = assertEquals(125.0, loan.copy(rate = "0").instalment!!, 1e-9)

    @Test fun noTimeNoInstalment() = assertNull(loan.copy(years = "0").instalment)

    @Test fun fieldsAcceptSums() = assertEquals(5100.0, saving.copy(start = "5000+100").startValue, 1e-9)

    @Test fun rateAndYearsAreClamped() {
        assertEquals(100.0, saving.copy(rate = "250").rateValue, 0.0)
        assertEquals(100, saving.copy(years = "500").yearsCount)
        assertEquals(100, saving.copy(years = "4294967296").yearsCount)
    }

    @Test fun tinyPositiveInterestConvergesToInterestFreeAmounts() {
        for (yearly in listOf(false, true)) {
            assertEquals(17000.0, saving.copy(rate = "0.00000000000001", yearly = yearly).balance, 1e-8)
            assertEquals(125.0, loan.copy(rate = "0.00000000000001", yearly = yearly).instalment!!, 1e-8)
        }
    }

    @Test fun nextMovesThroughTheKindsFields() {
        var s = InterestState()
        val seen = (1..4).map { s = s.press(NEXT_KEY); s.active }
        assertEquals(listOf(InterestField.Monthly, InterestField.Rate, InterestField.Years, InterestField.Start), seen)
        assertEquals(InterestField.Amount, s.withKind(InterestKind.Borrow).active)
    }

    @Test fun typingGoesIntoTheActiveField() {
        val s = InterestState(active = InterestField.Rate).press('2').press('.').press('5')
        assertEquals("2.5", s.rate)
    }

    @Test fun goalTakesTheSolvedFieldSlot() {
        assertEquals(
            listOf(InterestField.Start, InterestField.Goal, InterestField.Rate, InterestField.Years),
            InterestState(solve = InterestSolve.Monthly).fields,
        )
        assertEquals(
            listOf(InterestField.Amount, InterestField.Rate, InterestField.Goal),
            InterestState(kind = InterestKind.Borrow, solve = InterestSolve.Years).fields,
        )
        assertEquals(listOf(InterestField.Start, InterestField.Monthly, InterestField.Rate, InterestField.Years), saving.fields)
    }

    @Test fun typingGoesIntoTheGoal() {
        val s = InterestState(solve = InterestSolve.Monthly, active = InterestField.Goal).press('5')
        assertEquals("5", s.goal)
    }

    @Test fun switchingSolveKeepsTheActiveFieldShown() {
        assertEquals(InterestField.Start, InterestState(active = InterestField.Monthly).withSolve(InterestSolve.Monthly).active)
        assertEquals(InterestField.Monthly, InterestState(active = InterestField.Monthly).withSolve(InterestSolve.Years).active)
    }

    @Test fun solvesTheMonthlyPaymentForAGoal() {
        val s = InterestState(start = "5000", rate = "3.5", years = "10", goal = "30000", solve = InterestSolve.Monthly)
        val m = s.solvedMonthly!!
        // Plugged back in, the monthly payment reaches the goal.
        assertEquals(30000.0, s.copy(monthly = m.toString(), solve = InterestSolve.Balance).balance, 0.01)
    }

    @Test fun monthlyIsZeroWhenTheStartSumReachesTheGoal() =
        assertEquals(0.0, saving.copy(goal = "4000", solve = InterestSolve.Monthly).solvedMonthly!!, 1e-9)

    @Test fun monthlyWithNoGoalOrNoTimeHasNoAnswer() {
        assertNull(InterestState(years = "10", solve = InterestSolve.Monthly).solvedMonthly)
        assertNull(InterestState(start = "5000", years = "10", goal = "0", solve = InterestSolve.Monthly).solvedMonthly)
        assertNull(InterestState(start = "5000", years = "0", goal = "6000", solve = InterestSolve.Monthly).solvedMonthly)
    }

    @Test fun solvesTheYearsToReachAGoal() {
        val s = saving.copy(goal = "21430", solve = InterestSolve.Years)
        assertEquals(120, s.solvedMonths)
        assertTrue(s.balance >= 21430.0)
        assertTrue(s.balanceAt(119, s.startValue, s.monthlyValue, s.rateValue) < 21430.0)
    }

    @Test fun solvesTheYearsWithoutInterest() =
        assertEquals(11, saving.copy(rate = "0", goal = "6001", solve = InterestSolve.Years).solvedMonths)

    @Test fun yearsWithNoAnswer() {
        assertNull(saving.copy(goal = "100000000", rate = "0", solve = InterestSolve.Years).solvedMonths)
        assertNull(saving.copy(goal = "", solve = InterestSolve.Years).solvedMonths)
    }

    @Test fun solvesTheRateToReachAGoal() {
        val s = InterestState(start = "5000", monthly = "100", years = "10", goal = "30000", solve = InterestSolve.Rate)
        val r = s.solvedRate!!
        assertEquals(30000.0, s.copy(rate = r.toString(), solve = InterestSolve.Balance).balance, 0.01)
    }

    @Test fun rateWithNoAnswer() {
        // Below what 0 % gives, and above what MAX_RATE gives.
        assertNull(saving.copy(goal = "16000", solve = InterestSolve.Rate).solvedRate)
        assertNull(saving.copy(goal = "1000000000", solve = InterestSolve.Rate).solvedRate)
    }

    @Test fun solvesTheAmountForAnInstalment() {
        val s = InterestState(kind = InterestKind.Borrow, rate = "3.5", years = "10", goal = "148.33", solve = InterestSolve.Amount)
        assertEquals(15000.0, s.solvedAmount!!, 5.0)
        assertEquals(148.33, s.copy(amount = s.solvedAmount.toString(), solve = InterestSolve.Instalment).instalment!!, 0.01)
    }

    @Test fun solvesTheYearsToPayOffALoan() {
        val s = InterestState(kind = InterestKind.Borrow, amount = "15000", rate = "3.5", goal = "200", solve = InterestSolve.Years)
        assertEquals(85, s.solvedMonths)
        // The last instalment is smaller: everything together is less than n full instalments but more than n − 1.
        val repaid = s.repaid!!
        assertTrue(repaid > 200.0 * 84 && repaid <= 200.0 * 85 + 1e-6)
    }

    @Test fun interestFreeLoanYearsRepayExactlyTheAmount() {
        val s = InterestState(kind = InterestKind.Borrow, amount = "15000", rate = "0", goal = "125", solve = InterestSolve.Years)
        assertEquals(120, s.solvedMonths)
        assertEquals(15000.0, s.repaid!!, 1e-6)
    }

    @Test fun loanYearsWithNoAnswer() {
        // An instalment that never covers the interest, and one that needs more than MAX_YEARS.
        assertNull(InterestState(kind = InterestKind.Borrow, amount = "15000", rate = "3.5", goal = "40", solve = InterestSolve.Years).solvedMonths)
        assertNull(InterestState(kind = InterestKind.Borrow, amount = "15000", rate = "3.5", goal = "44", solve = InterestSolve.Years).solvedMonths)
    }

    @Test fun solvesTheRateForAnInstalment() {
        val s = InterestState(kind = InterestKind.Borrow, amount = "15000", years = "10", goal = "160", solve = InterestSolve.Rate)
        val r = s.solvedRate!!
        assertEquals(160.0, s.copy(rate = r.toString(), solve = InterestSolve.Instalment).instalment!!, 0.01)
    }

    @Test fun loanRateWithNoAnswer() {
        assertNull(InterestState(kind = InterestKind.Borrow, amount = "15000", years = "10", goal = "100", solve = InterestSolve.Rate).solvedRate)
        assertNull(InterestState(kind = InterestKind.Borrow, amount = "15000", years = "10", goal = "2000", solve = InterestSolve.Rate).solvedRate)
    }

    @Test fun solvedValuesFeedTheOtherAnswers() {
        val s = saving.copy(goal = "30000", solve = InterestSolve.Monthly)
        assertEquals(30000.0, s.balance, 0.01)
        assertEquals(s.paidIn + s.earned, s.balance, 1e-9)
    }

    @Test fun answeredOnlyWhenTheSolveHasAnAnswer() {
        assert(saving.answered)
        assert(!saving.copy(solve = InterestSolve.Rate, goal = "1000").answered) // below what 0 % gives
        assert(saving.copy(solve = InterestSolve.Rate, goal = "25000").answered)
    }
}
