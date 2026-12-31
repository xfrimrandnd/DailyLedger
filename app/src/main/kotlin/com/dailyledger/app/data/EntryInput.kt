package com.dailyledger.app.data

import com.dailyledger.core.AccountRef
import com.dailyledger.core.TransactionType

/** What the entry form collects. [amount] is the principal for loan repayments. */
data class EntryInput(
    val id: Long = 0,
    val requestId: String,
    val type: TransactionType,
    val epochDay: Long,
    val amount: Long,
    val interest: Long = 0,
    /** Cash or bank account; a card for card purchases. */
    val account: AccountRef,
    val toAccount: AccountRef? = null,
    val cardId: Long? = null,
    val loanId: Long? = null,
    val lendingId: Long? = null,
    val categoryId: Long? = null,
    val partyName: String = "",
    val phone: String = "",
    val institution: Boolean = false,
    val dueEpochDay: Long? = null,
    val rateBps: Int? = null,
    val paymentMethod: String = "",
    val description: String = "",
    val notes: String = "",
    val attachmentUri: String? = null,
)
