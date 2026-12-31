package com.dailyledger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountingTest {
    private val cash = AccountRef(AccountKind.CASH, 1)
    private val bank = AccountRef(AccountKind.BANK, 2)
    private val bank2 = AccountRef(AccountKind.BANK, 3)
    private val card = AccountRef(AccountKind.CREDIT_CARD, 1)
    private val loan = AccountRef(AccountKind.LOAN, 1)
    private val friend = AccountRef(AccountKind.RECEIVABLE, 1)
    private fun tk(n: Long) = n * 100

    private val start = Postings.openingBalance(bank, tk(100_000))
    private fun balances(vararg tx: List<Posting>) = Balances(tx.toList().flatten())

    @Test fun income() {
        val b = balances(start, Postings.income(bank, 1, tk(50_000)))
        assertEquals(tk(150_000), b.availableMoney)
        assertEquals(tk(50_000), b.income)
    }

    @Test fun expense() {
        val b = balances(start, Postings.expense(bank, 1, tk(5_000)))
        assertEquals(tk(95_000), b.availableMoney)
        assertEquals(tk(5_000), b.expense)
    }

    @Test fun borrowingIsNotIncome() {
        val b = balances(start, Postings.borrow(bank, loan, tk(20_000)))
        assertEquals(tk(120_000), b.of(bank))
        assertEquals(tk(20_000), b.loansOutstanding)
        assertEquals(0L, b.income)
        assertEquals(tk(100_000), b.netWorth)
    }

    @Test fun loanRepaymentWithInterest() {
        val borrow = Postings.borrow(bank, loan, tk(20_000))
        val b = balances(start, borrow, Postings.loanRepayment(bank, loan, tk(5_000)))
        assertEquals(tk(115_000), b.of(bank))
        assertEquals(tk(15_000), b.of(loan))
        assertEquals(0L, b.expense)
        val withInterest = balances(start, borrow, Postings.loanRepayment(bank, loan, tk(5_000), tk(300), 9))
        assertEquals(tk(114_700), withInterest.of(bank))
        assertEquals(tk(300), withInterest.expense)
        assertEquals(tk(15_000), withInterest.of(loan))
    }

    @Test fun cardPurchaseThenPayment() {
        val purchase = Postings.expense(card, 1, tk(10_000))
        val bought = balances(start, purchase)
        assertEquals(tk(10_000), bought.expense)
        assertEquals(tk(10_000), bought.of(card))
        assertEquals(tk(100_000), bought.of(bank))
        val paid = balances(start, purchase, Postings.cardPayment(bank, card, tk(10_000)))
        assertEquals(tk(90_000), paid.of(bank))
        assertEquals(0L, paid.of(card))
        assertEquals(tk(10_000), paid.expense)
    }

    @Test fun transferKeepsTotals() {
        val b = balances(start, Postings.transfer(bank, bank2, tk(10_000)))
        assertEquals(tk(90_000), b.of(bank))
        assertEquals(tk(10_000), b.of(bank2))
        assertEquals(tk(100_000), b.availableMoney)
        assertEquals(0L, b.income)
        assertEquals(0L, b.expense)
    }

    @Test fun lendingAndRepayment() {
        val lend = Postings.lend(bank, friend, tk(5_000))
        val b = balances(start, lend)
        assertEquals(tk(95_000), b.of(bank))
        assertEquals(tk(5_000), b.receivables)
        assertEquals(0L, b.expense)
        assertEquals(tk(100_000), b.netWorth)
        val back = balances(start, lend, Postings.lendingRepayment(cash, friend, tk(2_000)))
        assertEquals(tk(3_000), back.receivables)
        assertEquals(tk(2_000), back.cash)
    }

    @Test fun editingAndDeletingHistoryRecalculates() {
        val old = Postings.expense(bank, 1, tk(5_000))
        assertEquals(tk(92_000), balances(start, Postings.expense(bank, 1, tk(8_000))).of(bank))
        assertEquals(tk(95_000), balances(start, old).of(bank))
        assertEquals(tk(100_000), balances(start).of(bank))
    }

    @Test fun overpaymentIsDetected() {
        val b = balances(start, Postings.expense(card, 1, tk(100)), Postings.cardPayment(bank, card, tk(101)))
        assertEquals(listOf(card), b.overpaidAccounts())
    }

    @Test fun everyTransactionBalances() {
        listOf(start, Postings.openingCardDebt(card, 5), Postings.loanRepayment(bank, loan, 10, 2, 1))
            .forEach { assertEquals(0L, it.sumOf { p -> p.amount }) }
    }

    @Test fun invalidAmountsAndAccountsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { Postings.income(bank, 1, 0) }
        assertThrows(IllegalArgumentException::class.java) { Postings.income(card, 1, 5) }
        assertThrows(IllegalArgumentException::class.java) { Postings.transfer(bank, bank, 5) }
    }

    @Test fun annualBudgetAndSingleMonthEdit() {
        val year = Budgets.applyToYear(tk(30_000))
        assertEquals(12, year.size)
        assertTrue(year.values.all { it == tk(30_000) })
        val edited = Budgets.setMonth(year, 3, tk(35_000))
        assertEquals(tk(35_000), edited[3])
        assertTrue(edited.filterKeys { it != 3 }.values.all { it == tk(30_000) })
    }

    @Test fun budgetAlertThresholds() {
        assertEquals(BudgetStatus.WITHIN, Budgets.status(7_999, 10_000))
        assertEquals(BudgetStatus.WARNING, Budgets.status(8_000, 10_000))
        assertEquals(BudgetStatus.LIMIT_REACHED, Budgets.status(10_000, 10_000))
        assertEquals(BudgetStatus.OVERSPENT, Budgets.status(10_001, 10_000))
        assertEquals(BudgetStatus.NOT_SET, Budgets.status(5, 0))
    }

    @Test fun moneyParsingAndFormatting() {
        assertEquals(125_050L, Money.parse("1,250.50"))
        assertEquals(50_000L, Money.parse("৫০০"))
        assertEquals(10L, Money.parse("0.1"))
        listOf("", "-5", "1.234", "abc", ".5").forEach { assertNull(it, Money.parse(it)) }
        assertEquals("৳12,34,567.89", Money.format(123_456_789, "৳", true, false))
        assertEquals("-$1,234,567.00", Money.format(-123_456_700, "$", false, false))
        assertEquals("৳৫০০.০০", Money.format(50_000, "৳", true, true))
    }

    @Test fun pinHashing() {
        val stored = PinHasher.hash("2580")
        assertTrue(PinHasher.verify("2580", stored))
        assertFalse(PinHasher.verify("2581", stored))
        assertNotEquals(stored, PinHasher.hash("2580"))
        assertFalse(PinHasher.isValidPin("12a4"))
    }
}
