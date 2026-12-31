package com.dailyledger.app.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dailyledger.app.R
import com.dailyledger.app.data.*
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.components.*
import com.dailyledger.core.*
import java.time.LocalDate
import java.util.UUID

private val METHODS = listOf(
    "cash" to R.string.method_cash, "bank" to R.string.method_bank,
    "card" to R.string.method_card, "mobile" to R.string.method_mobile,
)

/** One form for every kind of entry. [ref] preselects the loan, lending or card being paid. */
@Composable
fun EntryScreen(viewModel: MainViewModel, data: LedgerData, type: TransactionType, id: Long, ref: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    val format = moneyFormatter(data.currency)
    val old = data.transaction(id)
    val oldPostings = data.record(id)?.postings.orEmpty()
    fun oldRef(vararg kinds: AccountKind) = oldPostings.find { it.account.kind in kinds }?.account
    val oldLoan = data.loans.find { it.transactionId == id }
    val oldLending = data.lendings.find { it.transactionId == id }
    val asset = arrayOf(AccountKind.CASH, AccountKind.BANK)
    // For a transfer the source is the credited (negative) side.
    val oldAccount = if (type == TransactionType.TRANSFER) oldPostings.find { it.amount < 0 }?.account
    else oldRef(*asset, AccountKind.CREDIT_CARD).takeIf { type == TransactionType.EXPENSE } ?: oldRef(*asset)
    val oldPrincipal = oldPostings.find { it.account.kind == AccountKind.LOAN }?.amount ?: 0L

    val requestId = rememberSaveable { UUID.randomUUID().toString() }
    var amount by rememberSaveable {
        mutableStateOf(
            old?.let { amountText(if (type == TransactionType.LOAN_REPAYMENT) oldPrincipal else it.amountMinor) }.orEmpty(),
        )
    }
    var interest by rememberSaveable {
        mutableStateOf(
            if (type == TransactionType.LOAN_REPAYMENT && old != null) amountText(old.amountMinor - oldPrincipal) else "",
        )
    }
    var day by rememberSaveable { mutableStateOf(old?.dateEpochDay ?: LocalDate.now().toEpochDay()) }
    var account by remember { mutableStateOf(oldAccount ?: data.accounts.firstOrNull()?.ref) }
    var toAccount by remember { mutableStateOf(oldPostings.find { it.amount > 0 && type == TransactionType.TRANSFER }?.account) }
    var cardId by remember { mutableStateOf(oldRef(AccountKind.CREDIT_CARD)?.id ?: ref.takeIf { type == TransactionType.CARD_PAYMENT && it > 0 }) }
    var loanId by remember { mutableStateOf(oldRef(AccountKind.LOAN)?.id ?: ref.takeIf { type == TransactionType.LOAN_REPAYMENT && it > 0 }) }
    var lendingId by remember { mutableStateOf(oldRef(AccountKind.RECEIVABLE)?.id ?: ref.takeIf { type == TransactionType.LENDING_REPAYMENT && it > 0 }) }
    var category by remember { mutableStateOf(old?.incomeCategoryId ?: old?.expenseCategoryId) }
    var party by rememberSaveable { mutableStateOf(oldLoan?.lenderName ?: oldLending?.personName ?: "") }
    var phone by rememberSaveable { mutableStateOf(oldLoan?.phone ?: oldLending?.phone ?: "") }
    var institution by rememberSaveable { mutableStateOf(oldLoan?.lenderType == "INSTITUTION") }
    var due by rememberSaveable { mutableStateOf(oldLoan?.dueEpochDay ?: oldLending?.expectedReturnEpochDay) }
    var rate by rememberSaveable { mutableStateOf(oldLoan?.interestRateBps?.let { amountText(it.toLong()) } ?: "") }
    var method by rememberSaveable { mutableStateOf(old?.paymentMethod?.ifBlank { "cash" } ?: "cash") }
    var description by rememberSaveable { mutableStateOf(old?.description ?: "") }
    var notes by rememberSaveable { mutableStateOf(old?.notes ?: "") }
    var attachment by rememberSaveable { mutableStateOf(old?.attachmentUri) }
    var invalid by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            attachment = uri.toString()
        }
    }

    val income = type == TransactionType.INCOME
    val needsCategory = income || type == TransactionType.EXPENSE
    val interestCategory = data.expenseCategories.find { it.presetKey == "interest_fees" }?.id
    val minor = Money.parse(amount) ?: 0L
    val interestMinor = if (type == TransactionType.LOAN_REPAYMENT) Money.parse(interest.ifBlank { "0" }) else 0L

    /** The postings this form would create, for the live preview. New loans and lendings use id -1. */
    val preview: List<Posting> = runCatching {
        val from = account!!
        when (type) {
            TransactionType.INCOME -> Postings.income(from, category ?: -1, minor)
            TransactionType.EXPENSE -> Postings.expense(from, category ?: -1, minor)
            TransactionType.TRANSFER -> Postings.transfer(from, toAccount!!, minor)
            TransactionType.BORROW -> Postings.borrow(from, loanRef(oldLoan?.id ?: -1), minor)
            TransactionType.LOAN_REPAYMENT ->
                Postings.loanRepayment(from, loanRef(loanId!!), minor, interestMinor!!, interestCategory ?: -1)
            TransactionType.LEND -> Postings.lend(from, lendingRef(oldLending?.id ?: -1), minor)
            TransactionType.LENDING_REPAYMENT -> Postings.lendingRepayment(from, lendingRef(lendingId!!), minor)
            TransactionType.CARD_PAYMENT -> Postings.cardPayment(from, cardRef(cardId!!), minor)
            TransactionType.OPENING -> emptyList()
        }
    }.getOrDefault(emptyList())

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(typeLabel(type)), style = MaterialTheme.typography.headlineSmall)
        TextInput(amount, { amount = it; invalid = false }, R.string.amount, number = true)
        if (type == TransactionType.LOAN_REPAYMENT) TextInput(interest, { interest = it }, R.string.interest_amount, number = true)

        if (type == TransactionType.BORROW) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!institution, { institution = false }, { Text(stringResource(R.string.from_person)) })
                FilterChip(institution, { institution = true }, { Text(stringResource(R.string.from_institution)) })
            }
        }
        if (type == TransactionType.BORROW || type == TransactionType.LEND) {
            TextInput(party, { party = it; invalid = false }, if (institution) R.string.bank_or_card else R.string.person_name)
            if (!institution) TextInput(phone, { phone = it }, R.string.phone)
        }
        when (type) {
            TransactionType.LOAN_REPAYMENT -> Picker(
                R.string.loan,
                data.loans.filter { data.balances.of(loanRef(it.id)) > 0 || it.id == loanId }
                    .map { it.id to "${it.lenderName} (${format(data.balances.of(loanRef(it.id)))})" },
                loanId,
            ) { loanId = it }
            TransactionType.LENDING_REPAYMENT -> Picker(
                R.string.person_name,
                data.lendings.filter { data.balances.of(lendingRef(it.id)) > 0 || it.id == lendingId }
                    .map { it.id to "${it.personName} (${format(data.balances.of(lendingRef(it.id)))})" },
                lendingId,
            ) { lendingId = it }
            TransactionType.CARD_PAYMENT -> Picker(
                R.string.credit_card,
                data.cards.map { it.id to "${it.name} (${format(data.balances.of(cardRef(it.id)))})" },
                cardId,
            ) { cardId = it }
            else -> Unit
        }

        val assets = data.accounts.map { it.ref to context.accountName(data, it.ref) }
        val sources = if (type == TransactionType.EXPENSE) {
            assets + data.cards.map { cardRef(it.id) to it.name }
        } else assets
        val incoming = type == TransactionType.INCOME || type == TransactionType.BORROW || type == TransactionType.LENDING_REPAYMENT
        Picker(if (incoming) R.string.received_into else R.string.paid_from, sources, account) { account = it }
        if (type == TransactionType.TRANSFER) Picker(R.string.transfer_to, assets, toAccount) { toAccount = it }

        if (needsCategory) {
            val categories = if (income) data.incomeCategories.map { it.id to context.named(it.presetKey, it.name) }
            else data.expenseCategories.map { it.id to context.named(it.presetKey, it.name) }
            Picker(R.string.category, categories, category) { category = it; invalid = false }
            Picker(R.string.payment_method, METHODS.map { it.first to context.getString(it.second) }, method) { method = it }
        }

        DateField(R.string.date, LocalDate.ofEpochDay(day)) { day = it.toEpochDay() }
        if (type == TransactionType.BORROW || type == TransactionType.LEND) {
            DateField(R.string.due_date, due?.let(LocalDate::ofEpochDay)) { due = it.toEpochDay() }
        }
        if (type == TransactionType.BORROW) TextInput(rate, { rate = it }, R.string.interest_rate, number = true)
        TextInput(description, { description = it }, R.string.description)
        TextInput(notes, { notes = it }, R.string.notes)
        OutlinedButton({ viewModel.openingExternalScreen(); picker.launch(arrayOf("image/*", "application/pdf")) }) {
            Text(stringResource(if (attachment == null) R.string.attach else R.string.attached_change))
        }

        // Live preview: balances without this transaction, then with what is typed now.
        val others = data.records.filter { it.id != id }.flatMap { it.postings }
        val before = Balances(others)
        val after = Balances(others + preview)
        val shown = preview.map { it.account }
            .filter { it.kind != AccountKind.INCOME && it.kind != AccountKind.EXPENSE }
        if (shown.isNotEmpty()) {
            LedgerCard {
                shown.forEach { a ->
                    val name = if (a.id < 0) party else context.accountName(data, a)
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    SummaryRow(stringResource(R.string.previous_balance), format(before.of(a)))
                    SummaryRow(stringResource(R.string.change), format(after.of(a) - before.of(a)))
                    SummaryRow(stringResource(R.string.new_balance), format(after.of(a)))
                    if (old != null) {
                        SummaryRow(stringResource(R.string.saved_balance), format(data.balances.of(a)))
                        SummaryRow(stringResource(R.string.difference), format(after.of(a) - data.balances.of(a)))
                    }
                }
                if (after.overpaidAccounts().isNotEmpty()) {
                    Text(stringResource(R.string.error_overpayment), color = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (invalid) Text(stringResource(R.string.error_input), color = MaterialTheme.colorScheme.error)
        Button(
            onClick = {
                val rateBps = if (rate.isBlank()) null else Money.parse(rate)?.toInt()
                val needsParty = type == TransactionType.BORROW || type == TransactionType.LEND
                if (preview.isEmpty() || (needsCategory && category == null) || (needsParty && party.isBlank()) ||
                    (rate.isNotBlank() && rateBps == null)
                ) {
                    invalid = true
                } else {
                    val input = EntryInput(
                        id = id, requestId = requestId, type = type, epochDay = day, amount = minor,
                        interest = interestMinor ?: 0L, account = account!!, toAccount = toAccount, cardId = cardId,
                        loanId = loanId, lendingId = lendingId,
                        categoryId = if (needsCategory) category else interestCategory.takeIf { (interestMinor ?: 0L) > 0L },
                        partyName = party.trim(), phone = phone, institution = institution, dueEpochDay = due,
                        rateBps = rateBps, paymentMethod = if (needsCategory) method else "",
                        description = description.trim(), notes = notes.trim(), attachmentUri = attachment,
                    )
                    viewModel.write(onDone) { save(input) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.confirm_save)) }
        TextButton(onDone, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
    }
}
