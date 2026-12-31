package com.dailyledger.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.components.*
import com.dailyledger.app.ui.theme.LocalFinanceColors
import com.dailyledger.core.*
import java.time.YearMonth

private enum class Edit { YEAR, MONTH }

@Composable
fun BudgetScreen(viewModel: MainViewModel, data: LedgerData) {
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthText)
    val context = LocalContext.current
    val colors = LocalFinanceColors.current
    val format = moneyFormatter(data.currency)
    val names = monthNames()
    var edit by remember { mutableStateOf<Edit?>(null) }
    var categoryId by remember { mutableStateOf<Long?>(null) }

    val budgetRow = data.budgetFor(month.year, month.monthValue)
    val budget = budgetRow?.amountMinor ?: 0L
    val inMonth = Reports.inMonth(data.records, month)
    val spent = inMonth.sumOf { it.expense }
    val byCategory = Reports.byCategory(inMonth, AccountKind.EXPENSE)
    val limits = data.budgetCategories.filter { it.monthlyBudgetId == budgetRow?.id }.associate { it.expenseCategoryId to it.amountMinor }
    val yearMonths = Reports.monthly(data.records, month.year)
    val yearTotal = data.budgets.filter { it.year == month.year }.sumOf { it.amountMinor }

    Page(R.string.nav_budget) {
        item { MonthSelector(month) { monthText = it.toString() } }
        item {
            LedgerCard {
                SummaryRow(stringResource(R.string.monthly_budget), format(budget))
                SummaryRow(stringResource(R.string.spent), format(spent), colors.expense)
                SummaryRow(stringResource(R.string.remaining), format(budget - spent))
                if (budget > 0) {
                    SummaryRow(stringResource(R.string.used), "${spent * 100 / budget}%")
                    LinearProgressIndicator(
                        progress = { (spent.toFloat() / budget).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                BudgetAlert(Budgets.status(spent, budget))
                Button({ edit = Edit.MONTH }) { Text(stringResource(R.string.edit_month)) }
                OutlinedButton({ viewModel.write { copyPreviousMonth(month.year, month.monthValue) } }) {
                    Text(stringResource(R.string.copy_previous))
                }
                OutlinedButton({ viewModel.write { resetMonth(month.year, month.monthValue) } }) {
                    Text(stringResource(R.string.reset_month))
                }
                Button({ edit = Edit.YEAR }) { Text(stringResource(R.string.apply_year)) }
            }
        }
        item {
            ChartCard(R.string.category_budgets) {
                data.expenseCategories.forEach { c ->
                    val used = byCategory[c.id] ?: 0L
                    val limit = limits[c.id] ?: 0L
                    Column(Modifier.fillMaxWidth().clickable { categoryId = c.id }.padding(vertical = 8.dp)) {
                        SummaryRow(
                            context.named(c.presetKey, c.name),
                            format(used) + if (limit > 0) " / " + format(limit) else "",
                        )
                        BudgetAlert(Budgets.status(used, limit))
                    }
                }
            }
        }
        item {
            ChartCard(R.string.month_comparison) {
                SummaryRow(stringResource(R.string.year_total), format(yearTotal))
                BarChart(
                    names,
                    listOf(
                        colors.debt to (1..12).map { data.budgetFor(month.year, it)?.amountMinor ?: 0L },
                        colors.expense to yearMonths.map { it.second },
                    ),
                    format,
                )
                (1..12).forEach {
                    SummaryRow(names[it - 1], format(yearMonths[it - 1].second) + " / " + format(data.budgetFor(month.year, it)?.amountMinor ?: 0L))
                }
            }
        }
    }

    edit?.let { which ->
        FormDialog(
            if (which == Edit.YEAR) R.string.apply_year else R.string.edit_month,
            listOf(Field(R.string.amount, if (budget > 0) amountText(budget) else "", true)),
            { edit = null },
        ) { v ->
            val amount = Money.parse(v[0]) ?: return@FormDialog false
            viewModel.write {
                if (which == Edit.YEAR) setYearBudget(month.year, amount) else setMonthBudget(month.year, month.monthValue, amount)
            }
            true
        }
    }
    categoryId?.let { id ->
        FormDialog(
            R.string.category_budgets,
            listOf(Field(R.string.amount_zero_removes, limits[id]?.let(::amountText).orEmpty(), true)),
            { categoryId = null },
        ) { v ->
            val amount = Money.parse(v[0].ifBlank { "0" }) ?: return@FormDialog false
            viewModel.write { setCategoryBudget(month.year, month.monthValue, id, amount) }
            true
        }
    }
}

@Composable
fun BudgetAlert(status: BudgetStatus) {
    val colors = LocalFinanceColors.current
    val (text, color) = when (status) {
        BudgetStatus.WARNING -> R.string.budget_warning to colors.debt
        BudgetStatus.LIMIT_REACHED -> R.string.budget_reached to colors.debt
        BudgetStatus.OVERSPENT -> R.string.budget_over to colors.expense
        else -> return
    }
    Text(stringResource(text), color = color)
}
