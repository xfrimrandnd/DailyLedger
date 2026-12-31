package com.dailyledger.core

enum class AccountKind { CASH, BANK, CREDIT_CARD, LOAN, RECEIVABLE, INCOME, EXPENSE, OPENING }

data class AccountRef(val kind: AccountKind, val id: Long)

/** One side of a transaction. Debits are positive, credits negative; a transaction always sums to zero. */
data class Posting(val account: AccountRef, val amount: Long)

enum class TransactionType {
    OPENING, INCOME, EXPENSE, TRANSFER, BORROW, LOAN_REPAYMENT, LEND, LENDING_REPAYMENT, CARD_PAYMENT
}

/** The only place where accounting rules are written. Every screen records money through these builders. */
object Postings {
    private val ASSET = setOf(AccountKind.CASH, AccountKind.BANK)

    fun openingBalance(account: AccountRef, amount: Long): List<Posting> {
        require(account.kind in ASSET) { "Opening balance needs a cash or bank account" }
        return pair(account, AccountRef(AccountKind.OPENING, 0), amount)
    }

    fun openingCardDebt(card: AccountRef, amount: Long): List<Posting> {
        require(card.kind == AccountKind.CREDIT_CARD)
        return pair(AccountRef(AccountKind.OPENING, 0), card, amount)
    }

    fun income(into: AccountRef, categoryId: Long, amount: Long): List<Posting> {
        require(into.kind in ASSET) { "Income must be received into cash or bank" }
        return pair(into, AccountRef(AccountKind.INCOME, categoryId), amount)
    }

    /** Also used for card purchases, card interest and card fees. */
    fun expense(paidFrom: AccountRef, categoryId: Long, amount: Long): List<Posting> {
        require(paidFrom.kind in ASSET || paidFrom.kind == AccountKind.CREDIT_CARD)
        return pair(AccountRef(AccountKind.EXPENSE, categoryId), paidFrom, amount)
    }

    fun transfer(from: AccountRef, to: AccountRef, amount: Long): List<Posting> {
        require(from.kind in ASSET && to.kind in ASSET) { "Transfers are between cash and bank accounts" }
        require(from != to) { "Source and destination must differ" }
        return pair(to, from, amount)
    }

    fun borrow(into: AccountRef, loan: AccountRef, amount: Long): List<Posting> {
        require(into.kind in ASSET && loan.kind == AccountKind.LOAN)
        return pair(into, loan, amount)
    }

    /** Principal reduces the debt; interest is a separate expense. */
    fun loanRepayment(
        from: AccountRef,
        loan: AccountRef,
        principal: Long,
        interest: Long = 0,
        interestCategoryId: Long = 0,
    ): List<Posting> {
        require(from.kind in ASSET && loan.kind == AccountKind.LOAN)
        require(principal >= 0 && interest >= 0 && (principal > 0 || interest > 0)) { "Amount must be positive" }
        require(interest == 0L || interestCategoryId > 0) { "Interest needs an expense category" }
        return buildList {
            if (principal > 0) add(Posting(loan, principal))
            if (interest > 0) add(Posting(AccountRef(AccountKind.EXPENSE, interestCategoryId), interest))
            add(Posting(from, -Math.addExact(principal, interest)))
        }
    }

    fun lend(from: AccountRef, receivable: AccountRef, amount: Long): List<Posting> {
        require(from.kind in ASSET && receivable.kind == AccountKind.RECEIVABLE)
        return pair(receivable, from, amount)
    }

    fun lendingRepayment(into: AccountRef, receivable: AccountRef, amount: Long): List<Posting> {
        require(into.kind in ASSET && receivable.kind == AccountKind.RECEIVABLE)
        return pair(into, receivable, amount)
    }

    fun cardPayment(from: AccountRef, card: AccountRef, amount: Long): List<Posting> {
        require(from.kind in ASSET && card.kind == AccountKind.CREDIT_CARD)
        return pair(card, from, amount)
    }

    private fun pair(debit: AccountRef, credit: AccountRef, amount: Long): List<Posting> {
        require(amount > 0) { "Amount must be positive" }
        return listOf(Posting(debit, amount), Posting(credit, -amount))
    }
}

/** All balances are derived from the postings; no total is ever stored or edited by hand. */
class Balances(private val postings: List<Posting>) {
    private val byAccount: Map<AccountRef, Long> =
        postings.groupBy { it.account }.mapValues { (_, list) -> list.sumExact() }

    private fun total(vararg kinds: AccountKind): Long = postings.filter { it.account.kind in kinds }.sumExact()

    /** Current balance for cash, bank and receivables; outstanding amount for cards and loans. */
    fun of(account: AccountRef): Long {
        val raw = byAccount[account] ?: 0L
        return if (account.kind == AccountKind.CREDIT_CARD || account.kind == AccountKind.LOAN) -raw else raw
    }

    fun deposits(account: AccountRef): Long = postings.filter { it.account == account && it.amount > 0 }.sumExact()
    fun withdrawals(account: AccountRef): Long = -postings.filter { it.account == account && it.amount < 0 }.sumExact()

    val cash get() = total(AccountKind.CASH)
    val bank get() = total(AccountKind.BANK)
    val availableMoney get() = total(AccountKind.CASH, AccountKind.BANK)
    val cardOutstanding get() = -total(AccountKind.CREDIT_CARD)
    val loansOutstanding get() = -total(AccountKind.LOAN)
    val receivables get() = total(AccountKind.RECEIVABLE)
    val income get() = -total(AccountKind.INCOME)
    val expense get() = total(AccountKind.EXPENSE)
    val netWorth get() = availableMoney + receivables - cardOutstanding - loansOutstanding

    /** Accounts that would end up owing less than nothing: over-payment or over-receipt. */
    fun overpaidAccounts(): List<AccountRef> = byAccount.keys.filter {
        (it.kind == AccountKind.CREDIT_CARD || it.kind == AccountKind.LOAN || it.kind == AccountKind.RECEIVABLE) &&
            of(it) < 0
    }

    private fun List<Posting>.sumExact(): Long = fold(0L) { sum, p -> Math.addExact(sum, p.amount) }
}
