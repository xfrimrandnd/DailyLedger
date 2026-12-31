package com.dailyledger.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.biometric.BiometricPrompt
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyledger.app.R
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.PinError
import com.dailyledger.app.ui.components.PinField

@Composable
fun LockScreen(viewModel: MainViewModel) {
    var pin by remember { mutableStateOf("") }
    val error by viewModel.pinError.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val activity = LocalContext.current as FragmentActivity
    val biometricTitle = stringResource(R.string.biometric)
    val usePin = stringResource(R.string.pin_enter)
    fun prompt() {
        BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    viewModel.unlockWithBiometric()
                }
            },
        ).authenticate(
            BiometricPrompt.PromptInfo.Builder().setTitle(biometricTitle).setNegativeButtonText(usePin).build(),
        )
    }
    Column(
        Modifier.fillMaxSize().imePadding().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.Lock, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.secondary)
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
        PinField(pin, { pin = it; viewModel.clearPinError() }, stringResource(R.string.pin_enter))
        PinErrorText(error)
        Button(
            onClick = { viewModel.unlock(pin); pin = "" },
            enabled = pin.length >= 4,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.unlock)) }
        if (preferences?.biometric == true) {
            TextButton(onClick = { prompt() }) { Text(biometricTitle) }
        }
    }
}

@Composable
fun PinErrorText(error: PinError?) {
    val id = when (error) {
        PinError.WRONG -> R.string.pin_wrong
        PinError.WAIT -> R.string.pin_wait
        null -> return
    }
    Text(stringResource(id), color = MaterialTheme.colorScheme.error)
}
