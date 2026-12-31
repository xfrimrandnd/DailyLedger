package com.dailyledger.app.io

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.withTransaction
import com.dailyledger.app.data.db.AppDatabase
import com.dailyledger.core.BackupCrypto
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

/** Parents before children, so a restore satisfies every foreign key. */
private val TABLES = listOf(
    "income_categories", "expense_categories", "bank_accounts", "credit_cards", "transactions",
    "ledger_entries", "loans", "loan_repayments", "lendings", "lending_repayments", "transfers",
    "monthly_budgets", "budget_categories", "app_settings",
)

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
) {
    suspend fun create(password: String): ByteArray = BackupCrypto.encrypt(dump(), password)

    suspend fun restore(file: ByteArray, password: String) = load(BackupCrypto.decrypt(file, password))

    private suspend fun dump(): ByteArray = db.withTransaction {
        val root = JSONObject().put("schema", 1)
        TABLES.forEach { table ->
            val rows = JSONArray()
            db.openHelper.writableDatabase.query("SELECT * FROM $table").use { cursor ->
                while (cursor.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until cursor.columnCount) {
                        val value: Any = when (cursor.getType(i)) {
                            Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                            Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                            else -> cursor.getString(i)
                        }
                        row.put(cursor.getColumnName(i), value)
                    }
                    rows.put(row)
                }
            }
            root.put(table, rows)
        }
        root.toString().toByteArray()
    }

    /** All or nothing: any bad row rolls back and the current data stays. */
    private suspend fun load(json: ByteArray) {
        val root = JSONObject(String(json))
        require(root.getInt("schema") == 1) { "Unsupported backup version" }
        db.withTransaction {
            val sql = db.openHelper.writableDatabase
            TABLES.asReversed().forEach { sql.execSQL("DELETE FROM $it") }
            TABLES.forEach { table ->
                val rows = root.getJSONArray(table)
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val values = ContentValues()
                    row.keys().forEach { column ->
                        when (val v = row.get(column)) {
                            JSONObject.NULL -> values.putNull(column)
                            is Number -> values.put(column, v.toLong())
                            else -> values.put(column, v.toString())
                        }
                    }
                    sql.insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
                }
            }
            sql.query("SELECT transactionId FROM ledger_entries GROUP BY transactionId HAVING SUM(amountMinor) != 0")
                .use { require(!it.moveToFirst()) { "Backup ledger is unbalanced" } }
        }
    }

    // ---- Automatic backups: private to this app, encrypted with a key held by Android Keystore ----

    private val folder get() = File(context.filesDir, "auto_backups").apply { mkdirs() }

    fun automaticBackups(): List<String> = folder.list()?.sortedDescending().orEmpty()

    suspend fun createAutomatic() {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, deviceKey()) }
        File(folder, "${LocalDate.now()}.dlb").writeBytes(cipher.iv + cipher.doFinal(dump()))
        automaticBackups().drop(7).forEach { File(folder, it).delete() }
    }

    suspend fun restoreAutomatic(name: String) {
        val bytes = File(folder, name).readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, deviceKey(), GCMParameterSpec(128, bytes, 0, 12))
        load(cipher.doFinal(bytes, 12, bytes.size - 12))
    }

    private fun deviceKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("auto_backup", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder("auto_backup", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }
}
