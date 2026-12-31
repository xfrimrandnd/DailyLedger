package com.dailyledger.core

import java.time.LocalDate
import java.time.YearMonth

/** A saved transaction as the reports see it. */
data class Record(
    val id: Long,
    val type: TransactionType,
    val date: LocalDate,
    val amount: Long,
    val postings: List<Posting>,
    val description: String = "",
) {
    val income: Long get() = -postings.filter { it.account.kind == AccountKind.INCOME }.sumOf { it.amount }
    val expense: Long get() = postings.filter { it.account.kind == AccountKind.EXPENSE }.sumOf { it.amount }
    fun touches(account: AccountRef) = postings.any { it.account == account }
}

object Reports {
    fun between(records: List<Record>, from: LocalDate, to: LocalDate) =
        records.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }

    fun balances(records: List<Record>) = Balances(records.flatMap { it.postings })

    fun balancesAsOf(records: List<Record>, date: LocalDate) = balances(records.filter { !it.date.isAfter(date) })

    /** Category id to total, for AccountKind.INCOME or AccountKind.EXPENSE. */
    fun byCategory(records: List<Record>, kind: AccountKind): Map<Long, Long> {
        require(kind == AccountKind.INCOME || kind == AccountKind.EXPENSE)
        val sign = if (kind == AccountKind.INCOME) -1 else 1
        return records.flatMap { it.postings }.filter { it.account.kind == kind }
            .groupBy { it.account.id }
            .mapValues { (_, list) -> sign * list.sumOf { it.amount } }
    }

    fun inMonth(records: List<Record>, month: YearMonth) = between(records, month.atDay(1), month.atEndOfMonth())

    /** Twelve (income, expense) pairs, January first. */
    fun monthly(records: List<Record>, year: Int): List<Pair<Long, Long>> = (1..12).map { m ->
        val list = inMonth(records, YearMonth.of(year, m))
        list.sumOf { it.income } to list.sumOf { it.expense }
    }

    fun netWorthByMonth(records: List<Record>, year: Int): List<Long> =
        (1..12).map { balancesAsOf(records, YearMonth.of(year, it).atEndOfMonth()).netWorth }
}

object Dates {
    /** Day 31 in a 30-day month means the last day of that month. */
    fun dayIn(month: YearMonth, day: Int): LocalDate = month.atDay(day.coerceIn(1, month.lengthOfMonth()))

    fun nextMonthly(day: Int, from: LocalDate): LocalDate {
        val thisMonth = dayIn(YearMonth.from(from), day)
        return if (thisMonth.isBefore(from)) dayIn(YearMonth.from(from).plusMonths(1), day) else thisMonth
    }
}

object Csv {
    /** Also stops spreadsheet programs from running typed text as a formula. */
    fun write(rows: List<List<String>>): String = rows.joinToString("\r\n", postfix = "\r\n") { row ->
        row.joinToString(",") { cell ->
            val risky = cell.isNotEmpty() && cell[0] in "=+-@\t\r" && cell.toDoubleOrNull() == null
            val safe = if (risky) "'$cell" else cell
            if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
        }
    }
}
