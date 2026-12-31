package com.dailyledger.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Query("SELECT * FROM bank_accounts ORDER BY id") fun accounts(): Flow<List<BankAccountEntity>>
    @Query("SELECT * FROM credit_cards ORDER BY id") fun cards(): Flow<List<CreditCardEntity>>
    @Query("SELECT * FROM income_categories ORDER BY id") fun incomeCategories(): Flow<List<IncomeCategoryEntity>>
    @Query("SELECT * FROM expense_categories ORDER BY id") fun expenseCategories(): Flow<List<ExpenseCategoryEntity>>
    @Query("SELECT * FROM transactions ORDER BY dateEpochDay DESC, id DESC") fun transactions(): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM ledger_entries") fun entries(): Flow<List<LedgerEntryEntity>>
    @Query("SELECT * FROM loans") fun loans(): Flow<List<LoanEntity>>
    @Query("SELECT * FROM loan_repayments") fun loanRepayments(): Flow<List<LoanRepaymentEntity>>
    @Query("SELECT * FROM lendings") fun lendings(): Flow<List<LendingEntity>>
    @Query("SELECT * FROM lending_repayments") fun lendingRepayments(): Flow<List<LendingRepaymentEntity>>
    @Query("SELECT * FROM monthly_budgets") fun budgets(): Flow<List<MonthlyBudgetEntity>>
    @Query("SELECT * FROM budget_categories") fun budgetCategories(): Flow<List<BudgetCategoryEntity>>
    @Query("SELECT * FROM app_settings") fun settings(): Flow<List<AppSettingsEntity>>

    @Query("SELECT * FROM ledger_entries") suspend fun entriesNow(): List<LedgerEntryEntity>
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun transaction(id: Long): TransactionEntity?
    @Insert suspend fun insertTransaction(transaction: TransactionEntity): Long
    @Update suspend fun updateTransaction(transaction: TransactionEntity)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun deleteTransaction(id: Long)
    @Insert suspend fun insertEntries(entries: List<LedgerEntryEntity>)
    @Query("DELETE FROM ledger_entries WHERE transactionId = :id") suspend fun deleteEntries(id: Long)

    @Insert suspend fun insertAccounts(accounts: List<BankAccountEntity>)
    @Insert suspend fun insertAccount(account: BankAccountEntity): Long
    @Update suspend fun updateAccount(account: BankAccountEntity)
    @Delete suspend fun deleteAccount(account: BankAccountEntity)
    @Insert suspend fun insertCard(card: CreditCardEntity): Long
    @Update suspend fun updateCard(card: CreditCardEntity)
    @Delete suspend fun deleteCard(card: CreditCardEntity)

    /** The OPENING transaction that holds an account's opening balance or a card's opening debt. */
    @Query(
        "SELECT t.id FROM transactions t JOIN ledger_entries e ON e.transactionId = t.id " +
            "WHERE t.type = 'OPENING' AND e.accountKind = :kind AND e.accountId = :id",
    )
    suspend fun openingId(kind: String, id: Long): Long?

    @Query(
        "SELECT COUNT(*) FROM ledger_entries e JOIN transactions t ON t.id = e.transactionId " +
            "WHERE t.type != 'OPENING' AND e.accountKind = :kind AND e.accountId = :id",
    )
    suspend fun activityCount(kind: String, id: Long): Int

    @Query("SELECT * FROM loans WHERE transactionId = :id") suspend fun loanByTransaction(id: Long): LoanEntity?
    @Insert suspend fun insertLoan(loan: LoanEntity): Long
    @Update suspend fun updateLoan(loan: LoanEntity)
    @Delete suspend fun deleteLoan(loan: LoanEntity)
    @Query("SELECT COUNT(*) FROM loan_repayments WHERE loanId = :id") suspend fun repaymentCount(id: Long): Int
    @Insert suspend fun insertLoanRepayment(row: LoanRepaymentEntity)
    @Query("DELETE FROM loan_repayments WHERE transactionId = :id") suspend fun deleteLoanRepayment(id: Long)

    @Query("SELECT * FROM lendings WHERE transactionId = :id") suspend fun lendingByTransaction(id: Long): LendingEntity?
    @Insert suspend fun insertLending(lending: LendingEntity): Long
    @Update suspend fun updateLending(lending: LendingEntity)
    @Delete suspend fun deleteLending(lending: LendingEntity)
    @Query("SELECT COUNT(*) FROM lending_repayments WHERE lendingId = :id") suspend fun returnCount(id: Long): Int
    @Insert suspend fun insertLendingRepayment(row: LendingRepaymentEntity)
    @Query("DELETE FROM lending_repayments WHERE transactionId = :id") suspend fun deleteLendingRepayment(id: Long)

    @Insert suspend fun insertTransfer(row: TransferEntity)
    @Query("DELETE FROM transfers WHERE transactionId = :id") suspend fun deleteTransfer(id: Long)

    @Query("SELECT * FROM monthly_budgets WHERE year = :year AND month = :month")
    suspend fun budget(year: Int, month: Int): MonthlyBudgetEntity?
    @Insert suspend fun insertBudget(budget: MonthlyBudgetEntity): Long
    @Update suspend fun updateBudget(budget: MonthlyBudgetEntity)
    @Query("SELECT * FROM budget_categories WHERE monthlyBudgetId = :id")
    suspend fun categoryBudgets(id: Long): List<BudgetCategoryEntity>
    @Query("DELETE FROM budget_categories WHERE monthlyBudgetId = :id AND expenseCategoryId = :categoryId")
    suspend fun deleteCategoryBudget(id: Long, categoryId: Long)
    @Query("DELETE FROM budget_categories WHERE monthlyBudgetId = :id") suspend fun clearCategoryBudgets(id: Long)
    @Insert suspend fun insertCategoryBudget(row: BudgetCategoryEntity)

    @Insert suspend fun insertIncomeCategories(categories: List<IncomeCategoryEntity>)
    @Insert suspend fun insertExpenseCategories(categories: List<ExpenseCategoryEntity>)
    @Query("UPDATE income_categories SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun renameIncomeCategory(id: Long, name: String, now: Long)
    @Query("UPDATE expense_categories SET name = :name, updatedAt = :now WHERE id = :id")
    suspend fun renameExpenseCategory(id: Long, name: String, now: Long)
    @Delete suspend fun deleteIncomeCategory(category: IncomeCategoryEntity)
    @Delete suspend fun deleteExpenseCategory(category: ExpenseCategoryEntity)

    @Query("SELECT value FROM app_settings WHERE `key` = :key") suspend fun settingNow(key: String): String?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSetting(setting: AppSettingsEntity)
}
