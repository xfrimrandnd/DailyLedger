package com.dailyledger.app.io

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dailyledger.app.MainActivity
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.data.LedgerRepository
import com.dailyledger.app.data.cardRef
import com.dailyledger.app.data.lendingRef
import com.dailyledger.app.data.loanRef
import com.dailyledger.core.BudgetStatus
import com.dailyledger.core.Budgets
import com.dailyledger.core.Dates
import com.dailyledger.core.Reports
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

enum class DueKind { CARD, LOAN, LENDING }

data class Due(val kind: DueKind, val name: String, val date: LocalDate, val amount: Long)

/** Unpaid card bills, loans and lendings with their next date. Used by reminders, calendar and lists. */
fun obligations(data: LedgerData, today: LocalDate): List<Due> {
    val cards = data.cards.mapNotNull { card ->
        val owed = data.balances.of(cardRef(card.id))
        if (owed > 0) Due(DueKind.CARD, card.name, Dates.nextMonthly(card.dueDay, today), owed) else null
    }
    val loans = data.loans.mapNotNull { loan ->
        val owed = data.balances.of(loanRef(loan.id))
        val due = loan.dueEpochDay
        if (owed > 0 && due != null) Due(DueKind.LOAN, loan.lenderName, LocalDate.ofEpochDay(due), owed) else null
    }
    val lendings = data.lendings.mapNotNull { lending ->
        val owed = data.balances.of(lendingRef(lending.id))
        val due = lending.expectedReturnEpochDay
        if (owed > 0 && due != null) Due(DueKind.LENDING, lending.personName, LocalDate.ofEpochDay(due), owed) else null
    }
    return (cards + loans + lendings).sortedBy { it.date }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkerDependencies {
    fun repository(): LedgerRepository
    fun backups(): BackupManager
}

/** Runs once a day: makes the automatic backup and posts due reminders. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val deps = EntryPointAccessors.fromApplication(applicationContext, WorkerDependencies::class.java)
        val data = deps.repository().data.first()
        if (data.settings["auto_backup"] != "0") deps.backups().createAutomatic()
        notifyDue(data)
        return Result.success()
    }

    private fun notifyDue(data: LedgerData) {
        val context = ContextCompat.getContextForLanguage(applicationContext)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED && android.os.Build.VERSION.SDK_INT >= 33
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("reminders", context.getString(R.string.reminders), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun post(id: Int, title: String, body: String) {
            val note = NotificationCompat.Builder(context, "reminders")
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title).setContentText(body)
                .setContentIntent(open).setAutoCancel(true)
                // Names and amounts are left off a locked screen.
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .build()
            manager.notify(id, note)
        }
        val today = LocalDate.now()
        obligations(data, today)
            .filter { data.settings["notify_${it.kind.name}"] != "0" && !it.date.isAfter(today.plusDays(3)) }
            .forEachIndexed { i, due ->
                val title = context.getString(
                    when (due.kind) {
                        DueKind.CARD -> R.string.due_card
                        DueKind.LOAN -> R.string.due_loan
                        DueKind.LENDING -> R.string.due_lending
                    },
                )
                post(100 + i, title, "${due.name} · ${due.date}")
            }
        val month = YearMonth.from(today)
        val budget = data.budgetFor(month.year, month.monthValue)?.amountMinor ?: 0
        val status = Budgets.status(Reports.inMonth(data.records, month).sumOf { it.expense }, budget)
        val message = when (status) {
            BudgetStatus.WARNING -> R.string.budget_warning
            BudgetStatus.LIMIT_REACHED -> R.string.budget_reached
            BudgetStatus.OVERSPENT -> R.string.budget_over
            else -> return
        }
        if (data.settings["notify_BUDGET"] != "0") post(1, context.getString(R.string.nav_budget), context.getString(message))
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS).build(),
            )
        }
    }
}
