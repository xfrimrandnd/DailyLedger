package com.dailyledger.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.components.*

@Composable
fun BackupScreen(viewModel: MainViewModel, data: LedgerData) {
    // Saved across the file picker, which can recreate the screen.
    var saveTo by rememberSaveable { mutableStateOf<String?>(null) }
    var restoreFrom by rememberSaveable { mutableStateOf<String?>(null) }
    var automatic by remember { mutableStateOf<String?>(null) }
    var list by remember { mutableStateOf(viewModel.automaticBackups()) }
    val message by viewModel.message.collectAsState()
    LaunchedEffect(message) { list = viewModel.automaticBackups() }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        saveTo = it?.toString()
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreFrom = it?.toString() }
    val enabled = data.settings["auto_backup"] != "0"

    Page(R.string.backup_restore) {
        item { Text(stringResource(R.string.backup_note)) }
        item {
            Button({ viewModel.openingExternalScreen(); create.launch("daily-ledger-backup.dlb") }) {
                Text(stringResource(R.string.create_backup))
            }
        }
        item {
            OutlinedButton({ viewModel.openingExternalScreen(); open.launch(arrayOf("*/*")) }) {
                Text(stringResource(R.string.restore_backup))
            }
        }
        item {
            FilterChip(enabled, { viewModel.write { putSetting("auto_backup", if (enabled) "0" else "1") } }, { Text(stringResource(R.string.auto_backup)) })
        }
        item { TextButton({ viewModel.backupNow() }) { Text(stringResource(R.string.backup_now)) } }
        items(list) { name ->
            TextButton({ automatic = name }) { Text(stringResource(R.string.restore_item, name.removeSuffix(".dlb"))) }
        }
    }

    saveTo?.let { uri ->
        FormDialog(R.string.create_backup, listOf(Field(R.string.backup_password, secret = true)), { saveTo = null }) { v ->
            if (v[0].length < 8) false else {
                viewModel.backup(Uri.parse(uri), v[0])
                true
            }
        }
    }
    restoreFrom?.let { uri ->
        FormDialog(R.string.restore_replaces, listOf(Field(R.string.backup_password, secret = true)), { restoreFrom = null }) { v ->
            if (v[0].isEmpty()) false else {
                viewModel.restore(Uri.parse(uri), v[0])
                true
            }
        }
    }
    automatic?.let { name -> ConfirmDialog(R.string.restore_replaces, { automatic = null }) { viewModel.restoreAutomatic(name) } }
}
