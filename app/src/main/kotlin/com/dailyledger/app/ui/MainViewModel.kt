package com.dailyledger.app.ui

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyledger.app.R
import com.dailyledger.app.data.LedgerData
import com.dailyledger.app.data.LedgerRepository
import com.dailyledger.app.data.LinkedRecordsException
import com.dailyledger.app.data.OverpaymentException
import com.dailyledger.app.data.Preferences
import com.dailyledger.app.data.SettingsStore
import com.dailyledger.app.io.BackupManager
import com.dailyledger.core.PinHasher
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PinError { WRONG, WAIT }

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repo: LedgerRepository,
    private val settings: SettingsStore,
    private val backups: BackupManager,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val data = repo.data.stateIn(viewModelScope, SharingStarted.Eagerly, LedgerData())

    /** Null until loaded, so protected content is never shown before the PIN check. */
    val preferences = settings.preferences.stateIn(viewModelScope, SharingStarted.Eagerly, null as Preferences?)

    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked = _locked.asStateFlow()
    private val _pinError = MutableStateFlow<PinError?>(null)
    val pinError = _pinError.asStateFlow()
    /** String resource to show in the message dialog. */
    private val _message = MutableStateFlow<Int?>(null)
    val message = _message.asStateFlow()

    private var busy = false
    private var backgroundedAt: Long? = null
    private var externalScreen = false

    init {
        viewModelScope.launch {
            repo.seedIfNeeded()
            _locked.value = settings.current().pinHash != null
        }
    }

    fun dismissMessage() { _message.value = null }

    /** Runs one write. Ignores a second tap while the first is still saving. */
    fun write(onDone: () -> Unit = {}, block: suspend LedgerRepository.() -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                repo.block()
                onDone()
            } catch (e: OverpaymentException) {
                _message.value = R.string.error_overpayment
            } catch (e: LinkedRecordsException) {
                _message.value = R.string.error_linked
            } catch (e: Exception) {
                _message.value = R.string.error_generic
            } finally {
                busy = false
            }
        }
    }

    private fun io(success: Int, block: suspend () -> Unit) {
        viewModelScope.launch {
            _message.value = try {
                withContext(Dispatchers.IO) { block() }
                success
            } catch (e: Exception) {
                R.string.error_file
            }
        }
    }

    /** Keeps the app unlocked while a system file picker is in front. */
    fun openingExternalScreen() { externalScreen = true }

    fun export(uri: Uri, write: (OutputStream) -> Unit) = io(R.string.export_done) {
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use(write)
    }

    fun backup(uri: Uri, password: String) = io(R.string.backup_done) {
        val bytes = backups.create(password)
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
    }

    fun restore(uri: Uri, password: String) = io(R.string.restore_done) {
        val bytes = checkNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }
        backups.restore(bytes, password)
    }

    fun automaticBackups() = backups.automaticBackups()
    fun restoreAutomatic(name: String) = io(R.string.restore_done) { backups.restoreAutomatic(name) }
    fun backupNow() = io(R.string.backup_done) { backups.createAutomatic() }

    fun onBackground() { backgroundedAt = SystemClock.elapsedRealtime() }

    fun onForeground() {
        val since = backgroundedAt ?: return
        backgroundedAt = null
        val limit = if (externalScreen) EXTERNAL_MS else AUTO_LOCK_MS
        externalScreen = false
        if (preferences.value?.pinHash != null && SystemClock.elapsedRealtime() - since > limit) _locked.value = true
    }

    fun unlock(pin: String) {
        viewModelScope.launch { if (checkPin(pin)) _locked.value = false }
    }

    fun unlockWithBiometric() {
        if (preferences.value?.biometric == true) _locked.value = false
    }

    /** Sets, changes (newPin) or removes (null) the PIN. An existing PIN must be proven first. */
    fun changePin(current: String, newPin: String?, onDone: () -> Unit) {
        viewModelScope.launch {
            if (settings.current().pinHash != null && !checkPin(current)) return@launch
            val hash = newPin?.let { withContext(Dispatchers.Default) { PinHasher.hash(it) } }
            settings.setPinHash(hash)
            onDone()
        }
    }

    fun clearPinError() { _pinError.value = null }
    fun setFollowSystemTheme(value: Boolean) { viewModelScope.launch { settings.setFollowSystemTheme(value) } }
    fun setBiometric(value: Boolean) { viewModelScope.launch { settings.setBiometric(value) } }

    private suspend fun checkPin(pin: String): Boolean {
        val prefs = settings.current()
        val stored = prefs.pinHash ?: return true
        if (System.currentTimeMillis() < prefs.lockedUntil) {
            _pinError.value = PinError.WAIT
            return false
        }
        val correct = withContext(Dispatchers.Default) { PinHasher.verify(pin, stored) }
        if (correct) {
            settings.setAttempts(0, 0)
            _pinError.value = null
        } else {
            val count = prefs.failedAttempts + 1
            val wait = count >= 5
            settings.setAttempts(if (wait) 0 else count, if (wait) System.currentTimeMillis() + 30_000 else 0)
            _pinError.value = if (wait) PinError.WAIT else PinError.WRONG
        }
        return correct
    }

    private companion object {
        const val AUTO_LOCK_MS = 30_000L
        const val EXTERNAL_MS = 180_000L
    }
}
