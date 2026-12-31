package com.dailyledger.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.data.ref
import com.dailyledger.app.ui.components.*
import com.dailyledger.core.*
import java.time.LocalDate

/** [start] preselects an account or card, for "history" links. */
@Composable
fun TransactionsScreen(data: LedgerData, start: AccountRef?, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var to by rememberSaveable { mutableStateOf<Long?>(null) }
    var year by rememberSaveable { mutableStateOf(0) }
    var month by rememberSaveable { mutableStateOf(0) }
    var account by remember { mutableStateOf(start) }
    var category by remember { mutableStateOf<AccountRef?>(null) }
    val all = stringResource(R.string.all)
    val names = monthNames()

    val shown = data.records.filter { r ->
        val kinds = r.postings.map { it.account.kind }
        val typeOk = when (type) {
            "" -> true
            "income" -> r.income > 0
            "expense" -> r.expense > 0
            "borrow" -> AccountKind.LOAN in kinds
            "lend" -> AccountKind.RECEIVABLE in kinds
            else -> AccountKind.CREDIT_CARD in kinds
        }
        val row = data.transaction(r.id)
        val text = r.postings.joinToString(" ") { context.accountName(data, it.account) } +
            " ${r.description} ${row?.notes.orEmpty()} ${amountText(r.amount)}"
        typeOk && (account == null || r.touches(account!!)) && (category == null || r.touches(category!!)) &&
            (from == null || r.date.toEpochDay() >= from!!) && (to == null || r.date.toEpochDay() <= to!!) &&
            (year == 0 || r.date.year == year) && (month == 0 || r.date.monthValue == month) &&
            text.contains(query.trim(), ignoreCase = true)
    }

    val types = listOf(
        "" to all, "income" to stringResource(R.string.type_income), "expense" to stringResource(R.string.type_expense),
        "borrow" to stringResource(R.string.borrowed), "lend" to stringResource(R.string.lent),
        "card" to stringResource(R.string.credit_card),
    )
    val accounts = listOf<Pair<AccountRef?, String>>(null to all) +
        data.accounts.map { it.ref to context.accountName(data, it.ref) } +
        data.cards.map { AccountRef(AccountKind.CREDIT_CARD, it.id) to it.name }
    val categories = listOf<Pair<AccountRef?, String>>(null to all) +
        data.incomeCategories.map { AccountRef(AccountKind.INCOME, it.id) to context.named(it.presetKey, it.name) } +
        data.expenseCategories.map { AccountRef(AccountKind.EXPENSE, it.id) to context.named(it.presetKey, it.name) }
    val years = listOf(0 to all) + data.records.map { it.date.year }.distinct().sorted().map { it to it.toString() }

    Page(R.string.nav_transactions) {
        item { TextInput(query, { query = it }, R.string.search) }
        item { Picker(R.string.type, types, type) { type = it } }
        item { Picker(R.string.account, accounts, account) { account = it } }
        item { Picker(R.string.category, categories, category) { category = it } }
        item { Picker(R.string.year, years, year) { year = it } }
        item { Picker(R.string.month, listOf(0 to all) + names.mapIndexed { i, n -> i + 1 to n }, month) { month = it } }
        item { DateField(R.string.from_date, from?.let(LocalDate::ofEpochDay)) { from = it.toEpochDay() } }
        item { DateField(R.string.to_date, to?.let(LocalDate::ofEpochDay)) { to = it.toEpochDay() } }
        item {
            TextButton({
                query = ""; type = ""; from = null; to = null; year = 0; month = 0; account = null; category = null
            }) { Text(stringResource(R.string.clear_filters)) }
        }
        item {
            LedgerCard {
                SummaryRow(stringResource(R.string.type_income), money(shown.sumOf { it.income }, data.currency))
                SummaryRow(stringResource(R.string.type_expense), money(shown.sumOf { it.expense }, data.currency))
            }
        }
        if (shown.isEmpty()) item { Text(stringResource(R.string.empty)) }
        items(shown, key = { it.id }) { TransactionRow(data, it) { onOpen(it.id) } }
    }
}
