package com.dailyledger.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dailyledger.app.data.LedgerRepository
import com.dailyledger.app.data.OverpaymentException
import com.dailyledger.app.data.db.AppDatabase
import com.dailyledger.app.data.db.TransactionEntity
import com.dailyledger.core.AccountKind
import com.dailyledger.core.AccountRef
import com.dailyledger.core.Postings
import com.dailyledger.core.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "ledger_test.db"
    private lateinit var db: AppDatabase
    private lateinit var repo: LedgerRepository
    private val bank = AccountRef(AccountKind.BANK, 2)

    private fun open() {
        db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        repo = LedgerRepository(db)
    }

    @Before fun setUp() = runBlocking {
        context.deleteDatabase(name)
        open()
        repo.seedIfNeeded()
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(name)
    }

    private fun tx(type: TransactionType, amount: Long, request: String, id: Long = 0) = TransactionEntity(
        id = id, requestId = request, type = type.name, dateEpochDay = 20_000, amountMinor = amount,
        createdAt = 1, updatedAt = 1,
    )

    @Test fun seedingTwiceAddsNothing() = runBlocking {
        repo.seedIfNeeded()
        assertEquals(5, repo.data.first().accounts.size)
        assertEquals(9, repo.data.first().incomeCategories.size)
        assertEquals(17, repo.data.first().expenseCategories.size)
    }

    @Test fun balancesSurviveReopenEditAndDelete() = runBlocking {
        val id = repo.record(tx(TransactionType.INCOME, 5_000, "a"), Postings.income(bank, 1, 5_000))
        db.close()
        open()
        assertEquals(5_000L, repo.data.first().balances.of(bank))
        repo.replace(tx(TransactionType.INCOME, 7_000, "a", id), Postings.income(bank, 1, 7_000))
        assertEquals(7_000L, repo.data.first().balances.of(bank))
        repo.delete(id)
        assertEquals(0L, repo.data.first().balances.availableMoney)
    }

    @Test fun duplicateSubmissionIsRejected() {
        runBlocking { repo.record(tx(TransactionType.INCOME, 10, "same"), Postings.income(bank, 1, 10)) }
        assertThrows(Exception::class.java) {
            runBlocking { repo.record(tx(TransactionType.INCOME, 10, "same"), Postings.income(bank, 1, 10)) }
        }
        runBlocking { assertEquals(10L, repo.data.first().balances.of(bank)) }
    }

    @Test fun overpaymentRollsBack() {
        val card = AccountRef(AccountKind.CREDIT_CARD, 1)
        assertThrows(OverpaymentException::class.java) {
            runBlocking { repo.record(tx(TransactionType.CARD_PAYMENT, 100, "p"), Postings.cardPayment(bank, card, 100)) }
        }
        runBlocking { assertEquals(0L, repo.data.first().balances.of(bank)) }
    }

    @Test fun loanWithRepaymentCannotBeDeletedAndBudgetsStayIndependent() = runBlocking {
        fun entry(type: TransactionType, amount: Long, loanId: Long? = null) = com.dailyledger.app.data.EntryInput(
            requestId = "$type", type = type, epochDay = 20_000, amount = amount, account = bank,
            loanId = loanId, partyName = "A",
        )
        repo.save(entry(TransactionType.BORROW, 20_000))
        val loan = repo.data.first().loans.single()
        repo.save(entry(TransactionType.LOAN_REPAYMENT, 5_000, loan.id))
        assertEquals(15_000L, repo.data.first().balances.loansOutstanding)
        assertThrows(com.dailyledger.app.data.LinkedRecordsException::class.java) {
            runBlocking { repo.delete(loan.transactionId) }
        }
        repo.setYearBudget(2026, 30_000)
        repo.setMonthBudget(2026, 3, 35_000)
        val budgets = repo.data.first().budgets.associate { it.month to it.amountMinor }
        assertEquals(35_000L, budgets[3])
        assertEquals(30_000L, budgets[4])
    }
}
