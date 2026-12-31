package com.dailyledger.core

enum class BudgetStatus { NOT_SET, WITHIN, WARNING, LIMIT_REACHED, OVERSPENT }

object Budgets {
    /** Month number (1..12) to amount. */
    fun applyToYear(amount: Long): Map<Int, Long> {
        require(amount >= 0)
        return (1..12).associateWith { amount }
    }

    fun setMonth(year: Map<Int, Long>, month: Int, amount: Long): Map<Int, Long> {
        require(month in 1..12 && amount >= 0)
        return year + (month to amount)
    }

    fun status(spent: Long, budget: Long): BudgetStatus = when {
        budget <= 0 -> BudgetStatus.NOT_SET
        spent > budget -> BudgetStatus.OVERSPENT
        spent == budget -> BudgetStatus.LIMIT_REACHED
        Math.multiplyExact(spent, 100) >= Math.multiplyExact(budget, 80) -> BudgetStatus.WARNING
        else -> BudgetStatus.WITHIN
    }
}
