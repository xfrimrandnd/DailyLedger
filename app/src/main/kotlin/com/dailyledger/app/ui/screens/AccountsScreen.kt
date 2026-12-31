package com.dailyledger.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.data.db.BankAccountEntity
import com.dailyledger.app.data.ref
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.components.*
import com.dailyledger.app.ui.theme.LocalFinanceColors
import com.dailyledger.core.*

@Composable
fun AccountsScreen(viewModel: MainViewModel, data: LedgerData, onHistory: (AccountRef) -> Unit) {
    val context = LocalContext.current
    val colors = LocalFinanceColors.current
    val format = moneyFormatter(data.currency)
    var editing by remember { mutableStateOf<BankAccountEntity?>(null) }
    var deleting by remember { mutableStateOf<BankAccountEntity?>(null) }
    fun opening(account: BankAccountEntity) = data.records
        .filter { it.type == TransactionType.OPENING && it.touches(account.ref) }.sumOf { it.amount }

    Page(R.string.nav_accounts) {
        item {
            LedgerCard {
                SummaryRow(stringResource(R.string.available_money), format(data.balances.availableMoney))
                Button({ editing = BankAccountEntity(kind = "BANK", createdAt = System.currentTimeMillis(), updatedAt = 0) }) {
                    Text(stringResource(R.string.add_account))
                }
            }
        }
        items(data.accounts, key = { it.id }) { account ->
            LedgerCard {
                Text(context.accountName(data, account.ref), style = MaterialTheme.typography.titleMedium)
                if (account.accountType.isNotBlank()) Text(account.accountType)
                if (account.numberOrNickname.isNotBlank()) Text(account.numberOrNickname)
                if (account.notes.isNotBlank()) Text(account.notes, style = MaterialTheme.typography.bodySmall)
                SummaryRow(stringResource(R.string.opening_balance), format(opening(account)))
                SummaryRow(stringResource(R.string.current_balance), format(data.balances.of(account.ref)))
                SummaryRow(
                    stringResource(R.string.total_deposits),
                    format(data.balances.deposits(account.ref) - opening(account)), colors.income,
                )
                SummaryRow(stringResource(R.string.total_withdrawals), format(data.balances.withdrawals(account.ref)), colors.expense)
                Row {
                    TextButton({ onHistory(account.ref) }) { Text(stringResource(R.string.history)) }
                    TextButton({ editing = account }) { Text(stringResource(R.string.edit)) }
                    if (account.kind == "BANK") TextButton({ deleting = account }) { Text(stringResource(R.string.delete)) }
                }
            }
        }
    }

    editing?.let { account ->
        val bank = if (account.id == 0L) "" else context.named(account.presetKey, account.bankName)
        FormDialog(
            if (account.id == 0L) R.string.add_account else R.string.edit,
            listOf(
                Field(R.string.bank_name, bank), Field(R.string.account_name, account.accountName),
                Field(R.string.account_type, account.accountType), Field(R.string.opening_balance, amountText(opening(account)), true),
                Field(R.string.account_number, account.numberOrNickname), Field(R.string.notes, account.notes),
            ),
            { editing = null },
        ) { v ->
            val amount = Money.parse(v[3].ifBlank { "0" })
            if (v[0].isBlank() || amount == null) return@FormDialog false
            // An unchanged preset name stays translatable.
            val renamed = v[0].trim().takeIf { account.presetKey == null || it != bank }
            val updated = account.copy(
                bankName = renamed, accountName = v[1].trim(), accountType = v[2].trim(),
                numberOrNickname = v[4].trim(), notes = v[5].trim(), updatedAt = System.currentTimeMillis(),
            )
            viewModel.write { saveAccount(updated, amount) }
            true
        }
    }
    deleting?.let { account ->
        ConfirmDialog(R.string.confirm_delete, { deleting = null }) { viewModel.write { deleteAccount(account) } }
    }
}
