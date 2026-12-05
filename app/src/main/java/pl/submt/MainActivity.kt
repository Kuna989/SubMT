package pl.submt

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import pl.submt.data.settings.AppTheme
import pl.submt.security.AppLock
import pl.submt.ui.SubMtApp
import pl.submt.ui.settings.PreferencesState
import pl.submt.ui.settings.SettingsViewModel
import pl.submt.ui.theme.SubMtTheme

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val settingsModel: SettingsViewModel by viewModels()
    private lateinit var prompt: BiometricPrompt
    // Wynik uwierzytelnienia obowiązuje tylko w pamięci bieżącej sesji.
    private var unlocked by mutableStateOf(false)
    private var authenticating by mutableStateOf(false)
    private var errorMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (authenticating && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) unlocked = true
                    authenticating = false
                    errorMessage = null
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authenticating = false
                    errorMessage = errString.toString()
                }
            })
        setContent {
            val preferences by settingsModel.state.collectAsStateWithLifecycle()
            val settings = (preferences as? PreferencesState.Ready)?.settings
            val dark = when (settings?.theme) {
                AppTheme.LIGHT -> false
                AppTheme.DARK -> true
                else -> isSystemInDarkTheme()
            }
            val navigationState = rememberSaveableStateHolder()
            SideEffect {
                if (settings?.lockRequested == false) {
                    unlocked = false
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            SubMtTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    if (settings != null && (!settings.lockRequested || unlocked)) {
                        navigationState.SaveableStateProvider("navigation") { SubMtApp() }
                    } else {
                        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center) {
                            when (preferences) {
                                PreferencesState.Loading -> CircularProgressIndicator()
                                PreferencesState.ReadError -> {
                                    Text(stringResource(R.string.pref_read_error))
                                    Button(onClick = settingsModel::retry) { Text(stringResource(R.string.rates_retry)) }
                                }
                                is PreferencesState.Ready -> {
                                    Text(stringResource(R.string.lock_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                                    errorMessage?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                                    Button(onClick = ::authenticate, enabled = !authenticating) {
                                        Text(stringResource(R.string.lock_unlock))
                                    }
                                    if (errorMessage != null && !AppLock.available(this@MainActivity)) {
                                        TextButton(onClick = { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }) {
                                            Text(stringResource(R.string.lock_device_settings))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun authenticate() {
        if (authenticating) return
        if (!AppLock.available(this)) {
            errorMessage = getString(R.string.lock_unavailable)
            return
        }
        errorMessage = null
        authenticating = true
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.lock_unlock))
            .setAllowedAuthenticators(AppLock.authenticators)
            .build())
    }

    override fun onStop() {
        unlocked = false
        super.onStop()
    }
}
