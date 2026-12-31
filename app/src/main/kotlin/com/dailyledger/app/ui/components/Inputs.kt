package com.dailyledger.app.ui.components

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.core.AccountKind
import com.dailyledger.core.AccountRef
import com.dailyledger.core.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A formatter usable inside lambdas, where the composable money() cannot be called. */
@Composable
fun moneyFormatter(currency: String): (Long) -> String {
    val bangla = LocalConfiguration.current.locales[0].language == "bn"
    return { minor ->
        Money.format(minor, CURRENCIES[currency] ?: currency, currency == "BDT" || currency == "INR", bangla)
    }
}

/** Plain digits for putting a stored amount back into a text field. */
fun amountText(minor: Long): String = "${minor / 100}.${(minor % 100).toString().padStart(2, '0')}"

@Composable
fun dateText(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]))

fun Context.named(presetKey: String?, name: String?): String =
    name?.takeIf { it.isNotBlank() } ?: presetLabel(presetKey)?.let { getString(it) }.orEmpty()

fun Context.accountName(data: LedgerData, ref: AccountRef): String = when (ref.kind) {
    AccountKind.CASH, AccountKind.BANK -> data.accounts.find { it.id == ref.id }?.let {
        named(it.presetKey, it.bankName) + if (it.accountName.isBlank()) "" else " · ${it.accountName}"
    }
    AccountKind.CREDIT_CARD -> data.cards.find { it.id == ref.id }?.name
    AccountKind.LOAN -> data.loans.find { it.id == ref.id }?.lenderName
    AccountKind.RECEIVABLE -> data.lendings.find { it.id == ref.id }?.personName
    AccountKind.INCOME -> data.incomeCategories.find { it.id == ref.id }?.let { named(it.presetKey, it.name) }
    AccountKind.EXPENSE -> data.expenseCategories.find { it.id == ref.id }?.let { named(it.presetKey, it.name) }
    AccountKind.OPENING -> getString(R.string.opening_balance)
}.orEmpty()

@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    number: Boolean = false,
    secret: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                secret -> KeyboardType.Password
                number -> KeyboardType.Decimal
                else -> KeyboardType.Text
            },
        ),
    )
}

@Composable
fun <T> Picker(label: Int, options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            val shown = options.find { it.first == selected }?.second ?: "-"
            Text(stringResource(label) + ": " + shown)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(value); open = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: Int, date: LocalDate?, onChange: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label) + ": " + if (date == null) "-" else dateText(date))
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text(stringResource(R.string.ok)) }
            },
        ) { DatePicker(state) }
    }
}

data class Field(val label: Int, val initial: String = "", val number: Boolean = false, val secret: Boolean = false)

/** A small form in a dialog. [onSave] returns false to keep it open because an input is invalid. */
@Composable
fun FormDialog(title: Int, fields: List<Field>, onDismiss: () -> Unit, onSave: (List<String>) -> Boolean) {
    var values by remember { mutableStateOf(fields.map { it.initial }) }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEachIndexed { i, field ->
                    TextInput(
                        values[i], { text -> values = values.toMutableList().also { it[i] = text }; invalid = false },
                        field.label, field.number, field.secret,
                    )
                }
                if (invalid) Text(stringResource(R.string.error_input), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (onSave(values)) onDismiss() else invalid = true }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun ConfirmDialog(text: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(text)) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text(stringResource(R.string.yes)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
