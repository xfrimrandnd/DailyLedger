package com.dailyledger.app.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.ui.components.*
import com.dailyledger.app.ui.theme.LocalFinanceColors
import com.dailyledger.core.AccountKind
import com.dailyledger.core.Record
import com.dailyledger.core.TransactionType

@StringRes
fun typeLabel(type: TransactionType): Int = when (type) {
    TransactionType.OPENING -> R.string.opening_balance
    TransactionType.INCOME -> R.string.type_income
    TransactionType.EXPENSE -> R.string.type_expense
    TransactionType.TRANSFER -> R.string.type_transfer
    TransactionType.BORROW -> R.string.type_borrow
    TransactionType.LOAN_REPAYMENT -> R.string.type_repay
    TransactionType.LEND -> R.string.type_lend
    TransactionType.LENDING_REPAYMENT -> R.string.type_receive
    TransactionType.CARD_PAYMENT -> R.string.type_card_payment
}

/** Padded scrolling screen with a title; the bottom space keeps the + button off the last row. */
@Composable
fun Page(@StringRes title: Int, content: LazyListScope.() -> Unit) {
    val heading = stringResource(title)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(heading, style = MaterialTheme.typography.headlineSmall) }
        content()
    }
}

@Composable
fun TransactionRow(data: LedgerData, record: Record, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalFinanceColors.current
    val parties = record.postings.filter { it.account.kind != AccountKind.OPENING }
        .joinToString(" · ") { context.accountName(data, it.account) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(typeLabel(record.type)), style = MaterialTheme.typography.titleSmall)
            Text(parties, style = MaterialTheme.typography.bodySmall)
            Text(
                dateText(record.date) + if (record.description.isBlank()) "" else " · ${record.description}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            money(record.amount, data.currency),
            color = when (record.type) {
                TransactionType.INCOME -> colors.income
                TransactionType.EXPENSE -> colors.expense
                TransactionType.BORROW, TransactionType.LOAN_REPAYMENT, TransactionType.CARD_PAYMENT -> colors.debt
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
