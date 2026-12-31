package com.dailyledger.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Never add fallbackToDestructiveMigration. A schema change needs a version bump and a Migration,
 * checked against the exported schema files in app/schemas.
 */
@Database(
    version = 1,
    exportSchema = true,
    entities = [
        TransactionEntity::class, IncomeCategoryEntity::class, ExpenseCategoryEntity::class,
        BankAccountEntity::class, CreditCardEntity::class, LoanEntity::class, LoanRepaymentEntity::class,
        LendingEntity::class, LendingRepaymentEntity::class, MonthlyBudgetEntity::class,
        BudgetCategoryEntity::class, TransferEntity::class, LedgerEntryEntity::class, AppSettingsEntity::class,
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
}
