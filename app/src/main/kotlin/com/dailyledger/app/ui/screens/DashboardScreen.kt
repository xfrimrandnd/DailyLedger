package com.dailyledger.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dailyledger.app.R
import com.dailyledger.app.data.*
import com.dailyledger.app.ui.components.*
import com.dailyledger.app.ui.theme.LocalFinanceColors
import com.dailyledger.core.*
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
fun monthNames(): List<String> {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    return java.time.Month.values().map { it.getDisplayName(TextStyle.SHORT, locale) }
}

@Composable
fun MonthSelector(month: YearMonth, onChange: (YearMonth) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton({ onChange(month.minusYears(1)) }) { Text("«") }
        TextButton({ onChange(month.minusMonths(1)) }) { Text("‹") }
        Text(
            monthNames()[month.monthValue - 1] + " " + month.year,
            Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        TextButton({ onChange(month.plusMonths(1)) }) { Text("›") }
        TextButton({ onChange(month.plusYears(1)) }) { Text("»") }
    }
}

@Composable
fun DashboardScreen(data: LedgerData, onOpen: (Long) -> Unit) {
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthText)
    var accountId by rememberSaveable { mutableStateOf(0L) }
    val context = LocalContext.current
    val colors = LocalFinanceColors.current
    val format = moneyFormatter(data.currency)
    val names = monthNames()
    val b = data.balances
    val account = data.accounts.find { it.id == accountId }
    // The account filter narrows cash-flow figures, charts and recent entries.
    val records = if (account == null) data.records else data.records.filter { it.touches(account.ref) }
    val inMonth = Reports.inMonth(records, month)
    val income = inMonth.sumOf { it.income }
    val expense = inMonth.sumOf { it.expense }
    val totalExpense = Reports.inMonth(data.records, month).sumOf { it.expense }
    val budget = data.budgetFor(month.year, month.monthValue)?.amountMinor ?: 0L
    fun loanTotal(type: String) = data.loans.filter { it.lenderType == type }.sumOf { b.of(loanRef(it.id)) }

    val summary = listOf(
        R.string.cash_balance to format(b.cash),
        R.string.bank_balance to format(b.bank),
        R.string.card_outstanding to format(b.cardOutstanding),
        R.string.person_borrowing to format(loanTotal("PERSON")),
        R.string.bank_loans to format(loanTotal("INSTITUTION")),
        R.string.money_lent to format(b.receivables),
        R.string.net_worth to format(b.netWorth),
    )
    val cashFlow = listOf(
        Triple(R.string.monthly_income, format(income), colors.income),
        Triple(R.string.monthly_expense, format(expense), colors.expense),
        Triple(R.string.net_cash_flow, format(income - expense), if (income >= expense) colors.income else colors.expense),
        Triple(
            R.string.remaining_budget, if (budget > 0) format(budget - totalExpense) else "-",
            if (totalExpense <= budget) colors.income else colors.expense,
        ),
    )
    val monthly = Reports.monthly(records, month.year)
    val years = (month.year - 4..month.year).toList()
    val yearly = years.map { y -> Reports.monthly(records, y).let { m -> m.sumOf { it.first } to m.sumOf { it.second } } }
    fun slices(kind: AccountKind) = Reports.byCategory(inMonth, kind).map { (id, v) -> context.accountName(data, AccountRef(kind, id)) to v }

    Page(R.string.nav_dashboard) {
        item { MonthSelector(month) { monthText = it.toString() } }
        item {
            Picker(
                R.string.account,
                listOf(0L to stringResource(R.string.all)) + data.accounts.map { it.id to context.accountName(data, it.ref) },
                accountId,
            ) { accountId = it }
        }
        item {
            LedgerCard {
                Text(stringResource(R.string.available_money), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(format(b.availableMoney), style = MaterialTheme.typography.headlineLarge)
                summary.forEach { SummaryRow(stringResource(it.first), it.second) }
            }
        }
        item { LedgerCard { cashFlow.forEach { SummaryRow(stringResource(it.first), it.second, it.third) } } }
        item {
            ChartCard(R.string.chart_monthly) {
                BarChart(names, listOf(colors.income to monthly.map { it.first }, colors.expense to monthly.map { it.second }), format)
            }
        }
        item {
            ChartCard(R.string.chart_annual) {
                BarChart(years.map { it.toString() }, listOf(colors.income to yearly.map { it.first }, colors.expense to yearly.map { it.second }), format)
            }
        }
        item { ChartCard(R.string.chart_expense) { DonutChart(slices(AccountKind.EXPENSE), format) } }
        item { ChartCard(R.string.chart_income) { DonutChart(slices(AccountKind.INCOME), format) } }
        item {
            ChartCard(R.string.chart_budget) {
                val spent = Reports.monthly(data.records, month.year).map { it.second }
                val budgets = (1..12).map { data.budgetFor(month.year, it)?.amountMinor ?: 0L }
                BarChart(names, listOf(colors.debt to budgets, colors.expense to spent), format)
            }
        }
        item {
            ChartCard(R.string.chart_accounts) {
                data.accounts.forEach { SummaryRow(context.accountName(data, it.ref), format(b.of(it.ref))) }
                BarChart(
                    data.accounts.map { context.accountName(data, it.ref) },
                    listOf(MaterialTheme.colorScheme.primary to data.accounts.map { b.of(it.ref) }), format,
                )
            }
        }
        item {
            ChartCard(R.string.chart_networth) {
                LineChart(names, Reports.netWorthByMonth(data.records, month.year), format)
            }
        }
        item { Text(stringResource(R.string.recent), style = MaterialTheme.typography.titleMedium) }
        if (records.isEmpty()) item { Text(stringResource(R.string.empty)) }
        items(records.take(10), key = { it.id }) { TransactionRow(data, it) { onOpen(it.id) } }
    }
}

@Composable
fun ChartCard(title: Int, content: @Composable ColumnScope.() -> Unit) {
    LedgerCard {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        content()
    }
}
