package com.dailyledger.app

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyledger.app.ui.MainViewModel
import com.dailyledger.app.ui.screens.LedgerNavigation
import com.dailyledger.app.ui.screens.LockScreen
import com.dailyledger.app.ui.theme.DailyLedgerTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // English is the default even on a phone set to Bangla.
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
        }
        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val locked by viewModel.locked.collectAsStateWithLifecycle()
            val hasPin = preferences?.pinHash != null
            // Hides balances in screenshots and the recent-apps list while a PIN is set.
            LaunchedEffect(hasPin) {
                if (hasPin) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            val followSystem = preferences?.followSystemTheme == true
            val darkSystem = isSystemInDarkTheme()
            // Keeps status-bar icons readable when the app is dark but the phone is in light mode.
            LaunchedEffect(followSystem, darkSystem) {
                val style = if (!followSystem || darkSystem) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            DailyLedgerTheme(followSystem = followSystem) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    when {
                        preferences == null || locked == null -> Unit
                        locked == true -> LockScreen(viewModel)
                        else -> LedgerNavigation(viewModel)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onForeground()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.onBackground()
    }
}
