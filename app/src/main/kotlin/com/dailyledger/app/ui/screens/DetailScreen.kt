package com.dailyledger.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.components.*
import com.dailyledger.core.AccountKind
import com.dailyledger.core.TransactionType

@Composable
fun DetailScreen(viewModel: MainViewModel, data: LedgerData, id: Long, onEdit: (TransactionType) -> Unit, onDone: () -> Unit) {
    val record = data.record(id) ?: return
    val row = data.transaction(id) ?: return
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    Page(typeLabel(record.type)) {
        item {
            LedgerCard {
                SummaryRow(stringResource(R.string.amount), money(record.amount, data.currency))
                SummaryRow(stringResource(R.string.date), dateText(record.date))
                record.postings.filter { it.account.kind != AccountKind.OPENING }.forEach {
                    SummaryRow(context.accountName(data, it.account), money(kotlin.math.abs(it.amount), data.currency))
                }
                if (row.description.isNotBlank()) SummaryRow(stringResource(R.string.description), row.description)
                if (row.notes.isNotBlank()) SummaryRow(stringResource(R.string.notes), row.notes)
                SummaryRow(stringResource(R.string.reference), "#${row.id}")
            }
        }
        row.attachmentUri?.let { uri ->
            item {
                OutlinedButton(onClick = {
                    viewModel.openingExternalScreen()
                    // The file may have been moved or no viewer may exist.
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                        )
                    }
                }) { Text(stringResource(R.string.open_attachment)) }
            }
        }
        if (record.type != TransactionType.OPENING) {
            item { Button({ onEdit(record.type) }) { Text(stringResource(R.string.edit)) } }
            item { OutlinedButton({ confirm = true }) { Text(stringResource(R.string.delete)) } }
        }
        item { TextButton(onDone) { Text(stringResource(R.string.back)) } }
    }
    if (confirm) {
        ConfirmDialog(R.string.confirm_delete, { confirm = false }) { viewModel.write(onDone) { delete(id) } }
    }
}
