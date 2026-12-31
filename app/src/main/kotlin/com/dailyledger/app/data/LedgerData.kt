package com.dailyledger.app.data

import com.dailyledger.app.data.db.*
import com.dailyledger.core.AccountKind
import com.dailyledger.core.AccountRef
import com.dailyledger.core.Posting
import com.dailyledger.core.Record
import com.dailyledger.core.Reports
import com.dailyledger.core.TransactionType
import java.time.LocalDate

fun LedgerEntryEntity.toPosting() = Posting(AccountRef(AccountKind.valueOf(accountKind), accountId), amountMinor)

val BankAccountEntity.ref get() = AccountRef(AccountKind.valueOf(kind), id)
fun cardRef(id: Long) = AccountRef(AccountKind.CREDIT_CARD, id)
fun loanRef(id: Long) = AccountRef(AccountKind.LOAN, id)
fun lendingRef(id: Long) = AccountRef(AccountKind.RECEIVABLE, id)

/** One consistent view of the database. Everything shown on screen is derived from it. */
data class LedgerData(
    val accounts: List<BankAccountEntity> = emptyList(),
    val cards: List<CreditCardEntity> = emptyList(),
    val incomeCategories: List<IncomeCategoryEntity> = emptyList(),
    val expenseCategories: List<ExpenseCategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val entries: List<LedgerEntryEntity> = emptyList(),
    val loans: List<LoanEntity> = emptyList(),
    val loanRepayments: List<LoanRepaymentEntity> = emptyList(),
    val lendings: List<LendingEntity> = emptyList(),
    val lendingRepayments: List<LendingRepaymentEntity> = emptyList(),
    val budgets: List<MonthlyBudgetEntity> = emptyList(),
    val budgetCategories: List<BudgetCategoryEntity> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val loaded: Boolean = false,
) {
    val currency: String get() = settings["currency"] ?: "BDT"

    /** Newest first. */
    val records: List<Record> by lazy {
        val postings = entries.groupBy { it.transactionId }
        transactions.map { t ->
            Record(
                t.id, TransactionType.valueOf(t.type), LocalDate.ofEpochDay(t.dateEpochDay), t.amountMinor,
                postings[t.id].orEmpty().map { it.toPosting() }, t.description,
            )
        }
    }
    val balances by lazy { Reports.balances(records) }

    fun transaction(id: Long) = transactions.find { it.id == id }
    fun record(id: Long) = records.find { it.id == id }
    fun budgetFor(year: Int, month: Int) = budgets.find { it.year == year && it.month == month }
}
