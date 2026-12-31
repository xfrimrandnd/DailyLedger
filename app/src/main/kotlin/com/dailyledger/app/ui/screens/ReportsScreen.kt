package com.dailyledger.app.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dailyledger.app.R
import com.dailyledger.app.data.*
import com.dailyledger.app.io.PdfReport
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.components.*
import com.dailyledger.core.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private val REPORTS = listOf(
    R.string.report_daily, R.string.report_weekly, R.string.report_monthly, R.string.report_annual,
    R.string.report_income, R.string.report_expense, R.string.cat_adobe_stock, R.string.cat_shutterstock,
    R.string.report_stock_compare, R.string.report_bank, R.string.report_card, R.string.borrowed, R.string.lent,
    R.string.net_worth, R.string.report_budget,
)

private typealias Rows = List<Pair<String, String>>

@Composable
fun ReportsScreen(viewModel: MainViewModel, data: LedgerData) {
    val context = LocalContext.current
    val format = moneyFormatter(data.currency)
    var report by rememberSaveable { mutableStateOf(R.string.report_monthly) }
    var fromDay by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1).toEpochDay()) }
    var toDay by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    var account by remember { mutableStateOf<AccountRef?>(null) }
    val from = LocalDate.ofEpochDay(fromDay)
    val to = LocalDate.ofEpochDay(toDay)

    fun choose(id: Int) {
        report = id
        val today = LocalDate.now()
        val start = when (id) {
            R.string.report_daily -> today
            R.string.report_weekly -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
            R.string.report_monthly, R.string.report_budget -> today.withDayOfMonth(1)
            else -> today.withDayOfYear(1)
        }
        fromDay = start.toEpochDay()
        toDay = today.toEpochDay()
    }

    val records = Reports.between(data.records, from, to).filter { account == null || it.touches(account!!) }
    val rows = buildReport(context, data, report, records, to, format)
    val title = stringResource(report)
    val subtitle = "$from – $to · ${data.currency}" + (account?.let { " · " + context.accountName(data, it) } ?: "")

    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) viewModel.export(uri) { PdfReport.write(it, title, subtitle, rows) }
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val text = csvOf(context, data, records)
            // The byte-order mark makes spreadsheet programs read Bangla correctly.
            viewModel.export(uri) { it.write(("\uFEFF" + text).toByteArray()) }
        }
    }

    Page(R.string.reports) {
        item { Picker(R.string.report, REPORTS.map { it to context.getString(it) }, report) { choose(it) } }
        item { DateField(R.string.from_date, from) { fromDay = it.toEpochDay() } }
        item { DateField(R.string.to_date, to) { toDay = it.toEpochDay() } }
        item {
            val options = listOf<Pair<AccountRef?, String>>(null to stringResource(R.string.all)) +
                data.accounts.map { it.ref to context.accountName(data, it.ref) } +
                data.cards.map { cardRef(it.id) to it.name }
            Picker(R.string.account, options, account) { account = it }
        }
        item { Button({ viewModel.openingExternalScreen(); pdf.launch("daily-ledger-report.pdf") }) { Text(stringResource(R.string.export_pdf)) } }
        item { OutlinedButton({ viewModel.openingExternalScreen(); csv.launch("daily-ledger-transactions.csv") }) { Text(stringResource(R.string.export_csv)) } }
        item {
            LedgerCard {
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
                if (rows.isEmpty()) Text(stringResource(R.string.empty))
                rows.forEach { SummaryRow(it.first, it.second) }
            }
        }
    }
}

fun csvOf(context: Context, data: LedgerData, records: List<Record>): String {
    val header = listOf(
        R.string.date, R.string.type, R.string.account, R.string.category, R.string.amount,
        R.string.currency, R.string.description, R.string.notes,
    ).map { context.getString(it) }
    val categories = setOf(AccountKind.INCOME, AccountKind.EXPENSE)
    val rows = records.map { r ->
        fun names(match: (Posting) -> Boolean) = r.postings.filter(match).joinToString(" | ") { context.accountName(data, it.account) }
        listOf(
            r.date.toString(), context.getString(typeLabel(r.type)),
            names { it.account.kind !in categories && it.account.kind != AccountKind.OPENING },
            names { it.account.kind in categories },
            amountText(r.amount), data.currency, r.description, data.transaction(r.id)?.notes.orEmpty(),
        )
    }
    return Csv.write(listOf(header) + rows)
}

private fun buildReport(
    context: Context,
    data: LedgerData,
    report: Int,
    records: List<Record>,
    asOf: LocalDate,
    format: (Long) -> String,
): Rows {
    fun row(label: Int, value: Long) = context.getString(label) to format(value)
    fun categories(kind: AccountKind): Rows = Reports.byCategory(records, kind).entries.sortedByDescending { it.value }
        .map { context.accountName(data, AccountRef(kind, it.key)) to format(it.value) }
    fun history(list: List<Record>): Rows = list.map { r ->
        "${r.date} · ${context.getString(typeLabel(r.type))} · " +
            r.postings.joinToString(", ") { context.accountName(data, it.account) } to format(r.amount)
    }
    fun summary(): Rows {
        val income = records.sumOf { it.income }
        val expense = records.sumOf { it.expense }
        return listOf(row(R.string.type_income, income), row(R.string.type_expense, expense), row(R.string.net_cash_flow, income - expense)) +
            history(records)
    }
    fun stockId(key: String) = data.incomeCategories.find { it.presetKey == key }?.id ?: -1
    fun platform(key: String): Rows {
        val ref = AccountRef(AccountKind.INCOME, stockId(key))
        val list = records.filter { it.touches(ref) }
        val months = list.groupBy { java.time.YearMonth.from(it.date) }.toSortedMap()
            .map { it.key.toString() to format(it.value.sumOf { r -> r.income }) }
        val years = list.groupBy { it.date.year }.toSortedMap()
            .map { it.key.toString() to format(it.value.sumOf { r -> r.income }) }
        return listOf(row(R.string.total, list.sumOf { it.income })) + months + years + history(list)
    }
    val balances = Reports.balancesAsOf(data.records, asOf)
    return when (report) {
        R.string.report_income -> categories(AccountKind.INCOME)
        R.string.report_expense -> categories(AccountKind.EXPENSE)
        R.string.cat_adobe_stock -> platform("adobe_stock")
        R.string.cat_shutterstock -> platform("shutterstock")
        R.string.report_stock_compare -> {
            val totals = Reports.byCategory(records, AccountKind.INCOME)
            listOf(
                row(R.string.cat_adobe_stock, totals[stockId("adobe_stock")] ?: 0),
                row(R.string.cat_shutterstock, totals[stockId("shutterstock")] ?: 0),
            )
        }
        R.string.report_bank -> data.accounts.map { context.accountName(data, it.ref) to format(balances.of(it.ref)) } +
            history(records.filter { r -> r.postings.any { it.account.kind == AccountKind.BANK } })
        R.string.report_card -> data.cards.map { it.name to format(balances.of(cardRef(it.id))) } +
            history(records.filter { r -> r.postings.any { it.account.kind == AccountKind.CREDIT_CARD } })
        R.string.borrowed -> data.loans.map { it.lenderName to format(balances.of(loanRef(it.id))) } +
            history(records.filter { r -> r.postings.any { it.account.kind == AccountKind.LOAN } })
        R.string.lent -> data.lendings.map { it.personName to format(balances.of(lendingRef(it.id))) } +
            history(records.filter { r -> r.postings.any { it.account.kind == AccountKind.RECEIVABLE } })
        R.string.net_worth -> listOf(
            row(R.string.cash_balance, balances.cash), row(R.string.bank_balance, balances.bank),
            row(R.string.money_lent, balances.receivables), row(R.string.card_outstanding, balances.cardOutstanding),
            row(R.string.loans, balances.loansOutstanding), row(R.string.net_worth, balances.netWorth),
        )
        R.string.report_budget -> (1..12).flatMap { m ->
            val month = java.time.YearMonth.of(asOf.year, m)
            val budget = data.budgetFor(asOf.year, m)?.amountMinor ?: 0
            val spent = Reports.inMonth(data.records, month).sumOf { it.expense }
            listOf("$month" to "${format(spent)} / ${format(budget)}")
        }
        else -> summary()
    }
}
