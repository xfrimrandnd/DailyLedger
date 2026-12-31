package com.dailyledger.app.ui.screens

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyledger.app.BuildConfig
import com.dailyledger.app.R
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.data.LedgerData
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import com.dailyledger.app.ui.components.ConfirmDialog
import com.dailyledger.app.ui.components.Field
import com.dailyledger.app.ui.components.FormDialog
import com.dailyledger.app.ui.components.named
import com.dailyledger.app.ui.components.CURRENCIES
import com.dailyledger.app.ui.components.LedgerCard
import com.dailyledger.app.ui.components.PinField
import com.dailyledger.core.PinHasher

private enum class PinAction { SAVE, REMOVE }
private data class CategoryEdit(val income: Boolean, val id: Long, val name: String)

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    state: LedgerData,
    onAccounts: () -> Unit,
    onBackup: () -> Unit,
    onExport: () -> Unit,
) {
    val context = LocalContext.current
    var category by remember { mutableStateOf<CategoryEdit?>(null) }
    var removing by remember { mutableStateOf<Pair<Boolean, Long>?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val hasPin = preferences?.pinHash != null
    var pinAction by remember { mutableStateOf<PinAction?>(null) }
    var showCategories by rememberSaveable { mutableStateOf(false) }
    val language = LocalConfiguration.current.locales[0].language

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Section(R.string.language) {
            // Each language is shown in its own script, so these two are deliberately not translated.
            listOf("en" to "English", "bn" to "বাংলা").forEach { (tag, name) ->
                FilterChip(
                    selected = language == tag,
                    onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) },
                    label = { Text(name) },
                )
            }
        }
        Section(R.string.theme) {
            val system = preferences?.followSystemTheme == true
            FilterChip(!system, { viewModel.setFollowSystemTheme(false) }, { Text(stringResource(R.string.theme_green)) })
            FilterChip(system, { viewModel.setFollowSystemTheme(true) }, { Text(stringResource(R.string.theme_system)) })
        }
        Section(R.string.currency, R.string.currency_note) {
            CURRENCIES.forEach { (code, symbol) ->
                FilterChip(state.currency == code, { viewModel.write { setCurrency(code) } }, { Text("$symbol $code") })
            }
        }
        Section(R.string.security, R.string.pin_forgot_note) {
            OutlinedButton({ pinAction = PinAction.SAVE }) {
                Text(stringResource(if (hasPin) R.string.pin_change else R.string.pin_set))
            }
            if (hasPin) {
                val biometric = preferences?.biometric == true
                FilterChip(biometric, { viewModel.setBiometric(!biometric) }, { Text(stringResource(R.string.biometric)) })
                OutlinedButton({ pinAction = PinAction.REMOVE }) { Text(stringResource(R.string.pin_remove)) }
            }
        }
        Section(R.string.notifications) {
            listOf(
                "CARD" to R.string.credit_cards, "LOAN" to R.string.borrowed,
                "LENDING" to R.string.lent, "BUDGET" to R.string.nav_budget,
            ).forEach { (key, label) ->
                val on = state.settings["notify_$key"] != "0"
                FilterChip(on, {
                    if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    viewModel.write { putSetting("notify_$key", if (on) "0" else "1") }
                }, { Text(stringResource(label)) })
            }
        }
        Section(R.string.data_management) {
            OutlinedButton(onAccounts) { Text(stringResource(R.string.nav_accounts)) }
            OutlinedButton(onBackup) { Text(stringResource(R.string.backup_restore)) }
            OutlinedButton(onExport) { Text(stringResource(R.string.export_data)) }
        }
        LedgerCard {
            Text(stringResource(R.string.categories), style = MaterialTheme.typography.titleMedium)
            TextButton({ showCategories = !showCategories }) {
                Text(stringResource(if (showCategories) R.string.hide else R.string.show))
            }
            if (showCategories) {
                listOf(true, false).forEach { income ->
                    Text(
                        stringResource(if (income) R.string.income_categories else R.string.expense_categories),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    val categories = if (income) state.incomeCategories.map { Triple(it.id, it.presetKey, it.name) }
                    else state.expenseCategories.map { Triple(it.id, it.presetKey, it.name) }
                    categories.forEach { (id, key, name) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(context.named(key, name), Modifier.weight(1f))
                            // Built-in categories are needed by reports and stay as they are.
                            if (key == null) {
                                TextButton({ category = CategoryEdit(income, id, name.orEmpty()) }) { Text(stringResource(R.string.edit)) }
                                TextButton({ removing = income to id }) { Text(stringResource(R.string.delete)) }
                            }
                        }
                    }
                    TextButton({ category = CategoryEdit(income, 0, "") }) { Text(stringResource(R.string.add_category)) }
                }
            }
        }
        LedgerCard {
            Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.about_text))
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME))
        }
    }

    category?.let { edit ->
        FormDialog(R.string.category, listOf(Field(R.string.category, edit.name)), { category = null }) { v ->
            val name = v[0].trim()
            if (name.isEmpty()) return@FormDialog false
            viewModel.write {
                if (edit.id == 0L) addCategory(edit.income, name) else renameCategory(edit.income, edit.id, name)
            }
            true
        }
    }
    removing?.let { (income, id) ->
        ConfirmDialog(R.string.confirm_delete, { removing = null }) { viewModel.write { deleteCategory(income, id) } }
    }

    pinAction?.let { action ->
        PinDialog(viewModel, hasPin, action) {
            viewModel.clearPinError()
            pinAction = null
        }
    }
}

@Composable
private fun Section(title: Int, note: Int? = null, content: @Composable () -> Unit) {
    LedgerCard {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
        if (note != null) {
            Text(
                stringResource(note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PinDialog(viewModel: MainViewModel, hasPin: Boolean, action: PinAction, onClose: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<Int?>(null) }
    val error by viewModel.pinError.collectAsStateWithLifecycle()
    val title = when {
        action == PinAction.REMOVE -> R.string.pin_remove
        hasPin -> R.string.pin_change
        else -> R.string.pin_set
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasPin) PinField(current, { current = it; viewModel.clearPinError() }, stringResource(R.string.pin_current))
                if (action == PinAction.SAVE) {
                    PinField(new, { new = it; problem = null }, stringResource(R.string.pin_new))
                    PinField(confirm, { confirm = it; problem = null }, stringResource(R.string.pin_confirm))
                }
                problem?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                PinErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                problem = when {
                    action == PinAction.REMOVE -> null
                    !PinHasher.isValidPin(new) -> R.string.pin_invalid
                    new != confirm -> R.string.pin_mismatch
                    else -> null
                }
                if (problem == null) {
                    viewModel.changePin(current, if (action == PinAction.REMOVE) null else new, onClose)
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}
