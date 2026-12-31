package com.dailyledger.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Schema version 1 covers every phase, so later phases add screens and not tables.
 * Money columns are Long minor units. Dates are LocalDate epoch days (the calendar date the user
 * picked, never shifted by timezone). createdAt/updatedAt are UTC epoch milliseconds.
 */

@Entity(tableName = "income_categories")
data class IncomeCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Built-in categories carry a key that is translated; custom ones carry a name. */
    val presetKey: String? = null,
    val name: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "expense_categories")
data class ExpenseCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val presetKey: String? = null,
    val name: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Cash and bank accounts. The opening balance is a ledger transaction, not a column. */
@Entity(tableName = "bank_accounts")
data class BankAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val presetKey: String? = null,
    val bankName: String? = null,
    val accountName: String = "",
    val accountType: String = "",
    val numberOrNickname: String = "",
    val notes: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "credit_cards")
data class CreditCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val issuer: String,
    val limitMinor: Long,
    val billingDay: Int,
    val dueDay: Int,
    val minimumPaymentMinor: Long = 0,
    /** Annual rate in hundredths of a percent: 2000 = 20.00%. */
    val interestRateBps: Int? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(IncomeCategoryEntity::class, ["id"], ["incomeCategoryId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(ExpenseCategoryEntity::class, ["id"], ["expenseCategoryId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [
        Index("dateEpochDay"), Index("incomeCategoryId"), Index("expenseCategoryId"),
        Index("requestId", unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Unique per form submission, so a double tap cannot save twice. */
    val requestId: String,
    val type: String,
    val dateEpochDay: Long,
    val amountMinor: Long,
    val paymentMethod: String = "",
    val description: String = "",
    val notes: String = "",
    val attachmentUri: String? = null,
    val incomeCategoryId: Long? = null,
    val expenseCategoryId: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Double-entry postings; the signed amounts of one transaction sum to zero. */
@Entity(
    tableName = "ledger_entries",
    foreignKeys = [ForeignKey(TransactionEntity::class, ["id"], ["transactionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("transactionId"), Index("accountKind", "accountId")],
)
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val accountKind: String,
    val accountId: Long,
    val amountMinor: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "loans",
    foreignKeys = [ForeignKey(TransactionEntity::class, ["id"], ["transactionId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("transactionId", unique = true)],
)
data class LoanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val lenderType: String,
    val lenderName: String,
    val phone: String = "",
    val dueEpochDay: Long? = null,
    val interestRateBps: Int? = null,
    val notes: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "loan_repayments",
    foreignKeys = [
        ForeignKey(LoanEntity::class, ["id"], ["loanId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(TransactionEntity::class, ["id"], ["transactionId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("loanId"), Index("transactionId", unique = true)],
)
data class LoanRepaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val loanId: Long,
    val transactionId: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "lendings",
    foreignKeys = [ForeignKey(TransactionEntity::class, ["id"], ["transactionId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("transactionId", unique = true)],
)
data class LendingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val personName: String,
    val phone: String = "",
    val expectedReturnEpochDay: Long? = null,
    val notes: String = "",
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "lending_repayments",
    foreignKeys = [
        ForeignKey(LendingEntity::class, ["id"], ["lendingId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(TransactionEntity::class, ["id"], ["transactionId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("lendingId"), Index("transactionId", unique = true)],
)
data class LendingRepaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lendingId: Long,
    val transactionId: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(TransactionEntity::class, ["id"], ["transactionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(BankAccountEntity::class, ["id"], ["fromAccountId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(BankAccountEntity::class, ["id"], ["toAccountId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("transactionId", unique = true), Index("fromAccountId"), Index("toAccountId")],
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val fromAccountId: Long,
    val toAccountId: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "monthly_budgets", indices = [Index("year", "month", unique = true)])
data class MonthlyBudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val year: Int,
    val month: Int,
    val amountMinor: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "budget_categories",
    foreignKeys = [
        ForeignKey(MonthlyBudgetEntity::class, ["id"], ["monthlyBudgetId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExpenseCategoryEntity::class, ["id"], ["expenseCategoryId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("monthlyBudgetId", "expenseCategoryId", unique = true), Index("expenseCategoryId")],
)
data class BudgetCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val monthlyBudgetId: Long,
    val expenseCategoryId: Long,
    val amountMinor: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

/** Settings that belong to the financial data and must travel with a backup. */
@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val key: String,
    val value: String,
    val createdAt: Long,
    val updatedAt: Long,
)
