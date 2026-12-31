package com.dailyledger.app.data

import androidx.room.withTransaction
import com.dailyledger.app.data.db.*
import com.dailyledger.core.AccountKind
import com.dailyledger.core.AccountRef
import com.dailyledger.core.Balances
import com.dailyledger.core.Posting
import com.dailyledger.core.Postings
import com.dailyledger.core.TransactionType
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class OverpaymentException : IllegalStateException("Payment exceeds the outstanding amount")
class LinkedRecordsException : IllegalStateException("Other records depend on this one")

/** Every write is atomic: a rejected or failed operation leaves the ledger exactly as it was. */
@Singleton
class LedgerRepository @Inject constructor(private val db: AppDatabase) {
    private val dao = db.ledgerDao()

    val data: Flow<LedgerData> = run {
        val base = combine(
            dao.accounts(), dao.cards(), dao.incomeCategories(), dao.expenseCategories(), dao.settings(),
        ) { accounts, cards, income, expense, settings ->
            LedgerData(
                accounts = accounts, cards = cards, incomeCategories = income, expenseCategories = expense,
                settings = settings.associate { it.key to it.value },
            )
        }
        val money = combine(dao.transactions(), dao.entries(), dao.budgets(), dao.budgetCategories()) { t, e, b, c ->
            LedgerData(transactions = t, entries = e, budgets = b, budgetCategories = c)
        }
        val links = combine(dao.loans(), dao.loanRepayments(), dao.lendings(), dao.lendingRepayments()) { l, lr, n, nr ->
            LedgerData(loans = l, loanRepayments = lr, lendings = n, lendingRepayments = nr)
        }
        combine(base, money, links) { a, m, l ->
            a.copy(
                transactions = m.transactions, entries = m.entries, budgets = m.budgets,
                budgetCategories = m.budgetCategories, loans = l.loans, loanRepayments = l.loanRepayments,
                lendings = l.lendings, lendingRepayments = l.lendingRepayments, loaded = true,
            )
        }
    }

    // ---- Low-level writes ----

    suspend fun record(transaction: TransactionEntity, postings: List<Posting>): Long = db.withTransaction {
        checkBalanced(transaction, postings)
        val id = dao.insertTransaction(transaction)
        dao.insertEntries(postings.toEntities(id, transaction.updatedAt))
        checkNotOverpaid()
        id
    }

    suspend fun replace(transaction: TransactionEntity, postings: List<Posting>): Unit = db.withTransaction {
        checkBalanced(transaction, postings)
        checkNotNull(dao.transaction(transaction.id)) { "Transaction not found" }
        dao.updateTransaction(transaction)
        dao.deleteEntries(transaction.id)
        dao.insertEntries(postings.toEntities(transaction.id, transaction.updatedAt))
        checkNotOverpaid()
    }

    /** Refuses to remove a loan or lending that still has repayments. */
    suspend fun delete(transactionId: Long): Unit = db.withTransaction {
        dao.loanByTransaction(transactionId)?.let {
            if (dao.repaymentCount(it.id) > 0) throw LinkedRecordsException()
            dao.deleteLoan(it)
        }
        dao.lendingByTransaction(transactionId)?.let {
            if (dao.returnCount(it.id) > 0) throw LinkedRecordsException()
            dao.deleteLending(it)
        }
        dao.deleteTransaction(transactionId)
        checkNotOverpaid()
    }

    // ---- The entry form ----

    suspend fun save(input: EntryInput): Unit = db.withTransaction {
        val now = System.currentTimeMillis()
        val old = if (input.id > 0) checkNotNull(dao.transaction(input.id)) else null
        check(old == null || old.type == input.type.name) { "The type of a transaction cannot change" }
        val total = Math.addExact(input.amount, input.interest)
        val income = input.type == TransactionType.INCOME
        val expense = input.type == TransactionType.EXPENSE || input.interest > 0
        val row = TransactionEntity(
            id = old?.id ?: 0, requestId = old?.requestId ?: input.requestId, type = input.type.name,
            dateEpochDay = input.epochDay, amountMinor = total, paymentMethod = input.paymentMethod,
            description = input.description, notes = input.notes, attachmentUri = input.attachmentUri,
            incomeCategoryId = input.categoryId.takeIf { income },
            expenseCategoryId = input.categoryId.takeIf { expense },
            createdAt = old?.createdAt ?: now, updatedAt = now,
        )
        val id = if (old == null) dao.insertTransaction(row) else old.id.also {
            dao.updateTransaction(row)
            dao.deleteEntries(it)
            dao.deleteLoanRepayment(it)
            dao.deleteLendingRepayment(it)
            dao.deleteTransfer(it)
        }
        val account = input.account
        val postings = when (input.type) {
            TransactionType.INCOME -> Postings.income(account, checkNotNull(input.categoryId), input.amount)
            TransactionType.EXPENSE -> Postings.expense(account, checkNotNull(input.categoryId), input.amount)
            TransactionType.TRANSFER -> {
                val to = checkNotNull(input.toAccount)
                dao.insertTransfer(
                    TransferEntity(transactionId = id, fromAccountId = account.id, toAccountId = to.id, createdAt = now, updatedAt = now),
                )
                Postings.transfer(account, to, input.amount)
            }
            TransactionType.BORROW -> Postings.borrow(account, loanRef(saveLoan(id, input, now)), input.amount)
            TransactionType.LOAN_REPAYMENT -> {
                val loanId = checkNotNull(input.loanId)
                dao.insertLoanRepayment(LoanRepaymentEntity(loanId = loanId, transactionId = id, createdAt = now, updatedAt = now))
                Postings.loanRepayment(account, loanRef(loanId), input.amount, input.interest, input.categoryId ?: 0)
            }
            TransactionType.LEND -> Postings.lend(account, lendingRef(saveLending(id, input, now)), input.amount)
            TransactionType.LENDING_REPAYMENT -> {
                val lendingId = checkNotNull(input.lendingId)
                dao.insertLendingRepayment(
                    LendingRepaymentEntity(lendingId = lendingId, transactionId = id, createdAt = now, updatedAt = now),
                )
                Postings.lendingRepayment(account, lendingRef(lendingId), input.amount)
            }
            TransactionType.CARD_PAYMENT -> Postings.cardPayment(account, cardRef(checkNotNull(input.cardId)), input.amount)
            TransactionType.OPENING -> error("Opening balances are edited on the account or card")
        }
        checkBalanced(row, postings)
        dao.insertEntries(postings.toEntities(id, now))
        checkNotOverpaid()
    }

    private suspend fun saveLoan(transactionId: Long, input: EntryInput, now: Long): Long {
        val old = dao.loanByTransaction(transactionId)
        val loan = LoanEntity(
            id = old?.id ?: 0, transactionId = transactionId,
            lenderType = if (input.institution) "INSTITUTION" else "PERSON",
            lenderName = input.partyName, phone = input.phone, dueEpochDay = input.dueEpochDay,
            interestRateBps = input.rateBps, notes = input.notes, createdAt = old?.createdAt ?: now, updatedAt = now,
        )
        if (old == null) return dao.insertLoan(loan)
        dao.updateLoan(loan)
        return old.id
    }

    private suspend fun saveLending(transactionId: Long, input: EntryInput, now: Long): Long {
        val old = dao.lendingByTransaction(transactionId)
        val lending = LendingEntity(
            id = old?.id ?: 0, transactionId = transactionId, personName = input.partyName, phone = input.phone,
            expectedReturnEpochDay = input.dueEpochDay, notes = input.notes,
            createdAt = old?.createdAt ?: now, updatedAt = now,
        )
        if (old == null) return dao.insertLending(lending)
        dao.updateLending(lending)
        return old.id
    }

    // ---- Accounts and cards ----

    suspend fun saveAccount(account: BankAccountEntity, opening: Long): Unit = db.withTransaction {
        require(opening >= 0)
        val id = if (account.id == 0L) dao.insertAccount(account) else account.id.also { dao.updateAccount(account) }
        val ref = AccountRef(AccountKind.valueOf(account.kind), id)
        setOpening(ref, opening) { Postings.openingBalance(ref, opening) }
        checkNotOverpaid()
    }

    suspend fun deleteAccount(account: BankAccountEntity): Unit = db.withTransaction {
        if (dao.activityCount(account.kind, account.id) > 0) throw LinkedRecordsException()
        dao.openingId(account.kind, account.id)?.let { dao.deleteTransaction(it) }
        dao.deleteAccount(account)
    }

    suspend fun saveCard(card: CreditCardEntity, openingDebt: Long): Unit = db.withTransaction {
        require(openingDebt >= 0)
        val id = if (card.id == 0L) dao.insertCard(card) else card.id.also { dao.updateCard(card) }
        setOpening(cardRef(id), openingDebt) { Postings.openingCardDebt(cardRef(id), openingDebt) }
        checkNotOverpaid()
    }

    suspend fun deleteCard(card: CreditCardEntity): Unit = db.withTransaction {
        val kind = AccountKind.CREDIT_CARD.name
        if (dao.activityCount(kind, card.id) > 0) throw LinkedRecordsException()
        dao.openingId(kind, card.id)?.let { dao.deleteTransaction(it) }
        dao.deleteCard(card)
    }

    private suspend fun setOpening(ref: AccountRef, amount: Long, postings: () -> List<Posting>) {
        val now = System.currentTimeMillis()
        val oldId = dao.openingId(ref.kind.name, ref.id)
        val old = oldId?.let { dao.transaction(it) }
        if (amount == 0L) {
            oldId?.let { dao.deleteTransaction(it) }
            return
        }
        val row = TransactionEntity(
            id = oldId ?: 0, requestId = old?.requestId ?: UUID.randomUUID().toString(),
            type = TransactionType.OPENING.name, dateEpochDay = old?.dateEpochDay ?: LocalDate.now().toEpochDay(),
            amountMinor = amount, createdAt = old?.createdAt ?: now, updatedAt = now,
        )
        val id = if (oldId == null) dao.insertTransaction(row) else oldId.also {
            dao.updateTransaction(row)
            dao.deleteEntries(it)
        }
        dao.insertEntries(postings().toEntities(id, now))
    }

    // ---- Budgets ----

    suspend fun setYearBudget(year: Int, amount: Long): Unit = db.withTransaction {
        require(amount >= 0)
        putSetting("annual_budget_$year", amount.toString())
        (1..12).forEach { upsertBudget(year, it, amount) }
    }

    suspend fun setMonthBudget(year: Int, month: Int, amount: Long): Unit = db.withTransaction {
        upsertBudget(year, month, amount)
    }

    /** Back to the amount last applied to the whole year. */
    suspend fun resetMonth(year: Int, month: Int): Unit = db.withTransaction {
        val id = upsertBudget(year, month, dao.settingNow("annual_budget_$year")?.toLong() ?: 0L)
        dao.clearCategoryBudgets(id)
    }

    suspend fun copyPreviousMonth(year: Int, month: Int): Unit = db.withTransaction {
        val source = dao.budget(if (month == 1) year - 1 else year, if (month == 1) 12 else month - 1)
            ?: return@withTransaction
        val id = upsertBudget(year, month, source.amountMinor)
        dao.clearCategoryBudgets(id)
        dao.categoryBudgets(source.id).forEach { dao.insertCategoryBudget(it.copy(id = 0, monthlyBudgetId = id)) }
    }

    /** An amount of zero removes the category budget. */
    suspend fun setCategoryBudget(year: Int, month: Int, categoryId: Long, amount: Long): Unit = db.withTransaction {
        val now = System.currentTimeMillis()
        val id = dao.budget(year, month)?.id ?: upsertBudget(year, month, 0)
        dao.deleteCategoryBudget(id, categoryId)
        if (amount > 0) {
            dao.insertCategoryBudget(
                BudgetCategoryEntity(monthlyBudgetId = id, expenseCategoryId = categoryId, amountMinor = amount, createdAt = now, updatedAt = now),
            )
        }
    }

    private suspend fun upsertBudget(year: Int, month: Int, amount: Long): Long {
        require(month in 1..12 && amount >= 0)
        val now = System.currentTimeMillis()
        val old = dao.budget(year, month)
            ?: return dao.insertBudget(MonthlyBudgetEntity(year = year, month = month, amountMinor = amount, createdAt = now, updatedAt = now))
        dao.updateBudget(old.copy(amountMinor = amount, updatedAt = now))
        return old.id
    }

    // ---- Categories and settings ----

    suspend fun addCategory(income: Boolean, name: String) {
        val now = System.currentTimeMillis()
        if (income) dao.insertIncomeCategories(listOf(IncomeCategoryEntity(name = name, createdAt = now, updatedAt = now)))
        else dao.insertExpenseCategories(listOf(ExpenseCategoryEntity(name = name, createdAt = now, updatedAt = now)))
    }

    suspend fun renameCategory(income: Boolean, id: Long, name: String) {
        val now = System.currentTimeMillis()
        if (income) dao.renameIncomeCategory(id, name, now) else dao.renameExpenseCategory(id, name, now)
    }

    /** The database refuses (foreign key) when a transaction or budget still uses the category. */
    suspend fun deleteCategory(income: Boolean, id: Long) {
        try {
            if (income) dao.deleteIncomeCategory(IncomeCategoryEntity(id = id, createdAt = 0, updatedAt = 0))
            else dao.deleteExpenseCategory(ExpenseCategoryEntity(id = id, createdAt = 0, updatedAt = 0))
        } catch (e: android.database.sqlite.SQLiteConstraintException) {
            throw LinkedRecordsException()
        }
    }

    suspend fun setCurrency(code: String) = putSetting("currency", code)

    suspend fun putSetting(key: String, value: String) {
        val now = System.currentTimeMillis()
        dao.putSetting(AppSettingsEntity(key, value, now, now))
    }

    /** Adds the default accounts and categories once. No transactions are ever created here. */
    suspend fun seedIfNeeded(): Unit = db.withTransaction {
        if (dao.settingNow("seeded") != null) return@withTransaction
        val now = System.currentTimeMillis()
        dao.insertAccounts(
            listOf(preset(AccountKind.CASH, "cash", now)) +
                listOf("dbbl", "brac", "city", "ebl").map { preset(AccountKind.BANK, it, now) },
        )
        dao.insertIncomeCategories(INCOME_KEYS.map { IncomeCategoryEntity(presetKey = it, createdAt = now, updatedAt = now) })
        dao.insertExpenseCategories(EXPENSE_KEYS.map { ExpenseCategoryEntity(presetKey = it, createdAt = now, updatedAt = now) })
        putSetting("seeded", "1")
    }

    private fun preset(kind: AccountKind, key: String, now: Long) =
        BankAccountEntity(kind = kind.name, presetKey = key, createdAt = now, updatedAt = now)

    private fun checkBalanced(transaction: TransactionEntity, postings: List<Posting>) {
        require(transaction.amountMinor > 0) { "Amount must be positive" }
        require(postings.size >= 2 && postings.fold(0L) { sum, p -> Math.addExact(sum, p.amount) } == 0L) {
            "Unbalanced transaction"
        }
    }

    private suspend fun checkNotOverpaid() {
        if (Balances(dao.entriesNow().map { it.toPosting() }).overpaidAccounts().isNotEmpty()) {
            throw OverpaymentException()
        }
    }

    private fun List<Posting>.toEntities(transactionId: Long, now: Long) = map {
        LedgerEntryEntity(
            transactionId = transactionId, accountKind = it.account.kind.name, accountId = it.account.id,
            amountMinor = it.amount, createdAt = now, updatedAt = now,
        )
    }

    companion object {
        val INCOME_KEYS = listOf(
            "salary", "freelancing", "adobe_stock", "shutterstock", "stock_photography",
            "business", "bonus", "investment", "other_income",
        )
        val EXPENSE_KEYS = listOf(
            "food", "groceries", "shopping", "transportation", "rent", "electricity", "internet",
            "mobile_recharge", "medical", "entertainment", "travel", "education", "family",
            "household", "subscriptions", "interest_fees", "other_expense",
        )
    }
}
