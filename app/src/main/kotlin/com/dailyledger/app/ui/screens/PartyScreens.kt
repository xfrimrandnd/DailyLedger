package com.dailyledger.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.dailyledger.app.R
import com.dailyledger.app.data.*
import com.dailyledger.app.data.db.CreditCardEntity
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.components.*
import com.dailyledger.core.*
import java.time.LocalDate

@Composable
fun CardsScreen(viewModel: MainViewModel, data: LedgerData, onPay: (Long) -> Unit, onHistory: (AccountRef) -> Unit) {
    val format = moneyFormatter(data.currency)
    var editing by remember { mutableStateOf<CreditCardEntity?>(null) }
    var deleting by remember { mutableStateOf<CreditCardEntity?>(null) }
    val limit = data.cards.sumOf { it.limitMinor }
    fun opening(id: Long) = data.records.filter { it.type == TransactionType.OPENING && it.touches(cardRef(id)) }.sumOf { it.amount }

    Page(R.string.credit_cards) {
        item {
            LedgerCard {
                SummaryRow(stringResource(R.string.credit_limit), format(limit))
                SummaryRow(stringResource(R.string.available_credit), format(limit - data.balances.cardOutstanding))
                SummaryRow(stringResource(R.string.card_outstanding), format(data.balances.cardOutstanding))
                Button({
                    editing = CreditCardEntity(
                        name = "", issuer = "", limitMinor = 0, billingDay = 1, dueDay = 15,
                        createdAt = System.currentTimeMillis(), updatedAt = 0,
                    )
                }) { Text(stringResource(R.string.add_card)) }
            }
        }
        items(data.cards, key = { it.id }) { card ->
            val owed = data.balances.of(cardRef(card.id))
            LedgerCard {
                Text("${card.name} · ${card.issuer}", style = MaterialTheme.typography.titleMedium)
                SummaryRow(stringResource(R.string.card_outstanding), format(owed))
                SummaryRow(stringResource(R.string.available_credit), format(card.limitMinor - owed))
                SummaryRow(stringResource(R.string.billing_date), dateText(Dates.nextMonthly(card.billingDay, LocalDate.now())))
                SummaryRow(stringResource(R.string.due_date), dateText(Dates.nextMonthly(card.dueDay, LocalDate.now())))
                SummaryRow(stringResource(R.string.minimum_payment), format(card.minimumPaymentMinor))
                card.interestRateBps?.let { SummaryRow(stringResource(R.string.interest_rate), amountText(it.toLong()) + "%") }
                Row {
                    TextButton({ onPay(card.id) }, enabled = owed > 0) { Text(stringResource(R.string.pay)) }
                    TextButton({ onHistory(cardRef(card.id)) }) { Text(stringResource(R.string.history)) }
                    TextButton({ editing = card }) { Text(stringResource(R.string.edit)) }
                    TextButton({ deleting = card }) { Text(stringResource(R.string.delete)) }
                }
            }
        }
    }

    editing?.let { card ->
        FormDialog(
            R.string.credit_card,
            listOf(
                Field(R.string.card_name, card.name), Field(R.string.issuer, card.issuer),
                Field(R.string.credit_limit, amountText(card.limitMinor), true),
                Field(R.string.opening_outstanding, amountText(opening(card.id).takeIf { card.id > 0 } ?: 0), true),
                Field(R.string.billing_day, card.billingDay.toString(), true), Field(R.string.due_day, card.dueDay.toString(), true),
                Field(R.string.minimum_payment, amountText(card.minimumPaymentMinor), true),
                Field(R.string.interest_rate, card.interestRateBps?.let { amountText(it.toLong()) }.orEmpty(), true),
            ),
            { editing = null },
        ) { v ->
            val cardLimit = Money.parse(v[2])
            val debt = Money.parse(v[3].ifBlank { "0" })
            val billing = v[4].toIntOrNull()?.takeIf { it in 1..31 }
            val due = v[5].toIntOrNull()?.takeIf { it in 1..31 }
            val minimum = Money.parse(v[6].ifBlank { "0" })
            val rate = if (v[7].isBlank()) null else Money.parse(v[7])?.toInt()
            if (v[0].isBlank() || cardLimit == null || debt == null || billing == null || due == null ||
                minimum == null || (v[7].isNotBlank() && rate == null)
            ) {
                return@FormDialog false
            }
            val updated = card.copy(
                name = v[0].trim(), issuer = v[1].trim(), limitMinor = cardLimit, billingDay = billing, dueDay = due,
                minimumPaymentMinor = minimum, interestRateBps = rate, updatedAt = System.currentTimeMillis(),
            )
            viewModel.write { saveCard(updated, debt) }
            true
        }
    }
    deleting?.let { card -> ConfirmDialog(R.string.confirm_delete, { deleting = null }) { viewModel.write { deleteCard(card) } } }
}

private data class Party(val id: Long, val transactionId: Long, val name: String, val ref: AccountRef, val due: Long?)

/** Borrowed money (borrowed = true) and money lent out share one layout. */
@Composable
fun PartiesScreen(data: LedgerData, borrowed: Boolean, onRepay: (Long) -> Unit, onOpen: (Long) -> Unit, onAdd: () -> Unit) {
    val format = moneyFormatter(data.currency)
    val parties = if (borrowed) {
        data.loans.map { Party(it.id, it.transactionId, it.lenderName, loanRef(it.id), it.dueEpochDay) }
    } else {
        data.lendings.map { Party(it.id, it.transactionId, it.personName, lendingRef(it.id), it.expectedReturnEpochDay) }
    }
    val principal = parties.sumOf { data.record(it.transactionId)?.amount ?: 0L }
    val remaining = parties.sumOf { data.balances.of(it.ref) }
    val repaymentIds = data.loanRepayments.map { it.transactionId }.toSet()
    val interest = data.records.filter { it.id in repaymentIds }.sumOf { it.expense }
    val today = LocalDate.now().toEpochDay()

    Page(if (borrowed) R.string.borrowed else R.string.lent) {
        item {
            LedgerCard {
                SummaryRow(stringResource(R.string.total_principal), format(principal))
                SummaryRow(stringResource(R.string.total_returned), format(principal - remaining))
                SummaryRow(stringResource(R.string.remaining), format(remaining))
                if (borrowed) SummaryRow(stringResource(R.string.interest_paid), format(interest))
                Button(onAdd) { Text(stringResource(if (borrowed) R.string.type_borrow else R.string.type_lend)) }
            }
        }
        item {
            ChartCard(R.string.by_person) {
                parties.groupBy { it.name }.forEach { (name, list) ->
                    SummaryRow(name, format(list.sumOf { data.balances.of(it.ref) }))
                }
            }
        }
        if (parties.isEmpty()) item { Text(stringResource(R.string.empty)) }
        // Unpaid first, earliest due date first.
        items(parties.sortedWith(compareBy<Party>({ data.balances.of(it.ref) == 0L }, { it.due ?: Long.MAX_VALUE })), key = { it.id }) { p ->
            val owed = data.balances.of(p.ref)
            LedgerCard {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                SummaryRow(stringResource(R.string.remaining), format(owed))
                p.due?.let {
                    SummaryRow(stringResource(R.string.due_date), dateText(LocalDate.ofEpochDay(it)))
                    if (owed > 0 && it < today) Text(stringResource(R.string.overdue), color = MaterialTheme.colorScheme.error)
                    else if (owed > 0) Text(stringResource(R.string.upcoming))
                }
                Row {
                    TextButton({ onRepay(p.id) }, enabled = owed > 0) {
                        Text(stringResource(if (borrowed) R.string.type_repay else R.string.type_receive))
                    }
                    TextButton({ onOpen(p.transactionId) }) { Text(stringResource(R.string.details)) }
                }
                data.records.filter { it.touches(p.ref) }.forEach { r -> TransactionRow(data, r) { onOpen(r.id) } }
            }
        }
    }
}
