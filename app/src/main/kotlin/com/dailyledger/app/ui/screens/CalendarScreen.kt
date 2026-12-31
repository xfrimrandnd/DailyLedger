package com.dailyledger.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.io.DueKind
import com.dailyledger.app.io.obligations
import com.dailyledger.app.ui.components.*
import com.dailyledger.app.ui.theme.LocalFinanceColors
import com.dailyledger.core.Dates
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(data: LedgerData, onOpen: (Long) -> Unit) {
    var monthText by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var day by rememberSaveable { mutableStateOf(LocalDate.now().toEpochDay()) }
    val month = YearMonth.parse(monthText)
    val selected = LocalDate.ofEpochDay(day)
    val colors = LocalFinanceColors.current
    val format = moneyFormatter(data.currency)
    val dues = obligations(data, LocalDate.now())
    val billing = data.cards.map { Dates.dayIn(month, it.billingDay) to it.name }
    // Card bills repeat monthly; loan and lending dates are single.
    val cardDue = data.cards.map { Dates.dayIn(month, it.dueDay) to it.name }
    val marked = data.records.map { it.date }.toSet() + billing.map { it.first } + cardDue.map { it.first } + dues.map { it.date }

    Page(R.string.calendar) {
        item { MonthSelector(month) { monthText = it.toString(); day = it.atDay(1).toEpochDay() } }
        item {
            // Weeks start on Saturday, as is usual in Bangladesh.
            val lead = (month.atDay(1).dayOfWeek.value + 1) % 7
            val cells = List(lead) { 0 } + (1..month.lengthOfMonth()).toList()
            Column {
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        (0 until 7).forEach { i ->
                            val number = week.getOrElse(i) { 0 }
                            Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                                if (number > 0) {
                                    val date = month.atDay(number)
                                    Text(
                                        number.toString() + if (date in marked) " •" else "",
                                        color = if (date == selected) colors.debt else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.clickable { day = date.toEpochDay() }.padding(8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            LedgerCard {
                Text(dateText(selected), style = MaterialTheme.typography.titleMedium)
                billing.filter { it.first == selected }.forEach { SummaryRow(stringResource(R.string.billing_date), it.second) }
                cardDue.filter { it.first == selected }.forEach { SummaryRow(stringResource(R.string.due_card), it.second) }
                dues.filter { it.date == selected && it.kind != DueKind.CARD }.forEach {
                    val label = if (it.kind == DueKind.LOAN) R.string.due_loan else R.string.due_lending
                    SummaryRow(stringResource(label) + " · " + it.name, format(it.amount))
                }
                data.records.filter { it.date == selected }.forEach { r -> TransactionRow(data, r) { onOpen(r.id) } }
            }
        }
        item { Text(stringResource(R.string.upcoming), style = MaterialTheme.typography.titleMedium) }
        items(dues) { due ->
            SummaryRow("${dateText(due.date)} · ${due.name}", format(due.amount), colors.debt)
        }
    }
}
